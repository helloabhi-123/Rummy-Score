import test from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, dirname, basename, resolve } from 'node:path';
import { createServer } from '../src/server.mjs';
import { Store } from '../src/store.mjs';
async function fixture(t){
  const {server,store}=createServer();await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
  const base=`http://127.0.0.1:${server.address().port}`;
  t.after(()=>new Promise(resolve=>{server.close(resolve);server.closeAllConnections();}));
  const request=async(path,{token,body,method}={})=>{
    const response=await fetch(base+path,{method:method||(body?'POST':'GET'),headers:{...(token?{Authorization:`Bearer ${token}`} : {}),'Content-Type':'application/json'},...(body?{body:JSON.stringify(body)}:{})});
    return {status:response.status,body:await response.json()};
  };
  const session=async name=>(await request('/v1/sessions',{body:{name}})).body;
  return {request,session,store};
}

test('authenticated profiles update all current rooms, notify polls, and preserve private identities',async t=>{
  const {request,session}=await fixture(t),host=await session('Profile host'),guest=await session('Profile guest');
  const room=(await request('/v1/rooms',{token:host.token,body:{}})).body;
  const path=`/v1/rooms/${room.code}`;
  await request(path+'/join',{token:guest.token,body:{}});
  const before=(await request(path,{token:host.token})).body;
  const waiting=request(path+`?after=${before.version}&wait=2`,{token:host.token});
  const saved=await request('/v1/profile',{token:guest.token,body:{name:'  Mira  ',avatar:'queen',playerId:host.playerId}});
  assert.equal(saved.status,200);assert.deepEqual(saved.body,{name:'Mira',avatar:'queen'});
  const updated=(await waiting).body;
  assert.ok(updated.version>before.version);
  assert.equal(updated.players.find(p=>p.id===host.playerId).name,'Profile host');
  assert.equal(updated.players.find(p=>p.id===guest.playerId).avatar,'queen');
  assert.equal(updated.players.find(p=>p.id===guest.playerId).name,'Mira');
  assert.equal(updated.players.some(p=>p.token!==undefined),false);
  const next=(await request('/v1/rooms',{token:guest.token,body:{}})).body;
  assert.equal(next.players[0].avatar,'queen');assert.equal(next.players[0].name,'Mira');
  assert.equal((await request('/v1/profile',{token:guest.token})).body.avatar,'queen');
  const version=updated.version;
  await request('/v1/profile',{token:guest.token,body:{name:'Mira',avatar:'queen'}});
  assert.equal((await request(path,{token:host.token})).body.version,version);
});

test('profiles reject invalid names, arbitrary image paths and unauthenticated changes',async t=>{
  const {request,session}=await fixture(t),p=await session('Safe profile');
  assert.equal((await request('/v1/profile',{body:{name:'Attacker',avatar:'logo'}})).status,401);
  for(const body of [{name:'',avatar:'logo'},{name:'x'.repeat(25),avatar:'king'},
      {name:'Bad\nName',avatar:'logo'},{name:'Safe profile',avatar:'https://untrusted.test/photo.jpg'}]) {
    assert.equal((await request('/v1/profile',{token:p.token,body})).status,400);
  }
  assert.deepEqual((await request('/v1/profile',{token:p.token})).body,{name:'Safe profile',avatar:'logo'});
});

test('editing a profile during a round preserves the cards, turn and deadline',async t=>{
  const {request,session}=await fixture(t),host=await session('Table host'),guest=await session('Table guest');
  let room=(await request('/v1/rooms',{token:host.token,body:{}})).body;
  const path=`/v1/rooms/${room.code}`;
  await request(path+'/join',{token:guest.token,body:{}});
  const move=async(p,action)=>{
    room=(await request(path,{token:p.token})).body;
    const result=await request(path+'/actions',{token:p.token,body:{version:room.version,requestId:randomUUID(),action}});
    assert.equal(result.status,200);return result.body;
  };
  await move(host,{type:'approve',playerId:guest.playerId});
  await move(host,{type:'ready',ready:true});await move(guest,{type:'ready',ready:true});
  await move(host,{type:'start'});
  const before=(await request(path,{token:guest.token})).body;
  assert.equal((await request('/v1/profile',{token:guest.token,body:{name:'Updated guest',avatar:'king'}})).status,200);
  const after=(await request(path,{token:guest.token})).body;
  assert.deepEqual(after.game,before.game);assert.equal(after.deadlineAt,before.deadlineAt);
  assert.equal(after.players.find(p=>p.id===guest.playerId).avatar,'king');
  assert.equal(after.players.find(p=>p.id===guest.playerId).ready,true);
});
test('six HTTP players create, join, approve, ready, start, draw and receive private views',async t=>{
  const {request,session}=await fixture(t),players=[];
  for(let i=0;i<7;i++)players.push(await session(`Player ${i+1}`));
  const host=players[0];let state=(await request('/v1/rooms',{token:host.token,body:{}})).body;
  const path=`/v1/rooms/${state.code}`;
  assert.match(state.code,/^[A-Z2-9]{6}$/);
  for(const player of players.slice(1,6)) assert.equal((await request(path+'/join',{token:player.token,body:{}})).status,200);
  assert.equal((await request(path+'/join',{token:players[6].token,body:{}})).status,400);
  const action=async(player,move,id=randomUUID())=>{
    state=(await request(path,{token:player.token})).body;
    return request(path+'/actions',{token:player.token,body:{version:state.version,requestId:id,action:move}});
  };
  assert.equal((await action(players[1],{type:'ready',ready:true})).status,400);
  assert.equal((await action(players[1],{type:'start'})).status,400);
  for(const p of players.slice(1,6))assert.equal((await action(host,{type:'approve',playerId:p.playerId})).status,200);
  for(const p of players.slice(0,6))assert.equal((await action(p,{type:'ready',ready:true})).status,200);
  const started=await action(host,{type:'start'});assert.equal(started.status,200);assert.equal(started.body.phase,'playing');
  const allHands=new Set(),views=[];
  for(const p of players.slice(0,6)){
    const view=(await request(path,{token:p.token})).body;
    views.push(view);
    assert.equal(view.game.hand.length,13);assert.equal(view.game.hands,undefined);assert.equal(view.game.deck,undefined);
    for(const id of view.game.hand){assert.equal(allHands.has(id),false);allHands.add(id);}
    assert.ok(view.players.every(row=>row.hand===undefined && row.token===undefined));
  }
  for(const view of views) for(const hiddenId of allHands) if(!view.game.hand.includes(hiddenId)) assert.equal(JSON.stringify(view).includes(`"${hiddenId}"`),false);
  assert.equal((await request(path,{token:players[6].token})).status,403);
  assert.equal((await request(path)).status,401);
  assert.equal((await action(host,{type:'draw',source:'closed'})).status,400);
  const turn=players[1],id=randomUUID();state=(await request(path,{token:turn.token})).body;
  const payload={version:state.version,requestId:id,action:{type:'draw',source:'closed'}};
  const results=await Promise.all([request(path+'/actions',{token:turn.token,body:payload}),request(path+'/actions',{token:turn.token,body:payload})]);
  assert.ok(results.every(r=>r.status===200));assert.ok(results.every(r=>r.body.game.hand.length===14));
  assert.equal((await request(path+'/actions',{token:turn.token,body:{...payload,requestId:randomUUID()}})).status,409);
  const before=(await request(path,{token:host.token})).body;
  const waiting=request(path+`?after=${before.version}&wait=2`,{token:host.token});
  const hand=results[0].body.game.hand;
  assert.equal((await action(turn,{type:'discard',cardId:hand.at(-1)})).status,200);
  const update=await waiting;assert.equal(update.body.game.turnId,players[2].playerId);
  assert.equal((await request(path,{token:turn.token})).body.selfId,turn.playerId);
});
test('SQLite restart preserves seat credentials, state and action receipts',()=>{
  const directory=mkdtempSync(join(tmpdir(),'rummy-test-')),path=join(directory,'test.db');
  let store=new Store(path);
  try{
    const session=store.session('Owner'),player=store.authenticate(session.token),room=store.create(player);
    const command={version:room.version,requestId:randomUUID(),action:{type:'ready',ready:true}};
    const changed=store.action(room.code,player,command);store.close();store=new Store(path);
    assert.equal(store.authenticate(session.token).id,player.id);
    assert.equal(store.get(room.code).players[0].ready,true);
    assert.equal(store.action(room.code,player,command).version,changed.version);
    assert.throws(()=>store.authenticate(session.token+'x'));
    const hashes=store.db.prepare('SELECT token_hash FROM sessions').all();assert.notEqual(hashes[0].token_hash,session.token);
  }finally{store.close();assert.equal(dirname(resolve(directory)),resolve(tmpdir()));assert.ok(basename(directory).startsWith('rummy-test-'));rmSync(directory,{recursive:true,force:true});}
});
test('removed guests lose access and cannot submit actions',async t=>{
  const {request,session}=await fixture(t),host=await session('Host'),guest=await session('Guest');
  const room=(await request('/v1/rooms',{token:host.token,body:{}})).body,path=`/v1/rooms/${room.code}`;
  const joined=(await request(path+'/join',{token:guest.token,body:{}})).body;
  assert.equal((await request(path+'/actions',{token:host.token,body:{version:joined.version,requestId:randomUUID(),action:{type:'remove',playerId:guest.playerId}}})).status,200);
  assert.equal((await request(path,{token:guest.token})).status,403);
});
test('an active round and retry receipt survive a server/database restart',()=>{
  const directory=mkdtempSync(join(tmpdir(),'rummy-test-')),path=join(directory,'game.db');let store=new Store(path);
  try {
    const sessions=['One','Two','Three'].map(name=>store.session(name)),players=sessions.map(s=>store.authenticate(s.token));
    let room=store.create(players[0]);
    for(const p of players.slice(1))room=store.join(room.code,p);
    const command=(player,action)=>{room=store.action(room.code,player,{version:room.version,requestId:randomUUID(),action});};
    for(const p of players.slice(1))command(players[0],{type:'approve',playerId:p.id});
    for(const p of players)command(p,{type:'ready',ready:true});
    command(players[0],{type:'start'});
    const draw={version:room.version,requestId:randomUUID(),action:{type:'draw',source:'closed'}};
    room=store.action(room.code,players[1],draw);const hand=[...room.game.hands[players[1].id]];
    store.close();store=new Store(path);
    const rejoined=store.join(room.code,store.authenticate(sessions[1].token));
    assert.equal(rejoined.phase,'playing');assert.deepEqual(rejoined.game.hands[players[1].id],hand);
    assert.equal(store.action(room.code,players[1],draw).version,room.version+1);
    assert.equal(store.view(rejoined,players[1].id).game.hand.length,14);
    assert.equal(store.view(rejoined,players[0].id).game.hand.length,13);
    assert.equal(store.view(rejoined,players[0].id).game.hands,undefined);
  } finally {store.close();assert.equal(dirname(resolve(directory)),resolve(tmpdir()));assert.ok(basename(directory).startsWith('rummy-test-'));rmSync(directory,{recursive:true,force:true});}
});
test('finished match results are committed with the final action',()=>{
  const store=new Store(':memory:');
  try {
    const host=store.authenticate(store.session('Host').token),guest=store.authenticate(store.session('Guest').token);
    let room=store.create(host);room=store.join(room.code,guest);
    const act=(p,action)=>room=store.action(room.code,p,{version:room.version,requestId:randomUUID(),action});
    act(host,{type:'approve',playerId:guest.id});act(host,{type:'ready',ready:true});act(guest,{type:'ready',ready:true});act(host,{type:'start'});act(guest,{type:'drop'});
    assert.equal(room.phase,'finished');assert.equal(room.game.winner,host.id);
    const match=store.db.prepare('SELECT * FROM matches WHERE room_code=?').get(room.code);
    assert.equal(match.status,'finished');assert.equal(match.winner_id,host.id);assert.deepEqual(JSON.parse(match.result_json),{[guest.id]:40,[host.id]:0});
    assert.throws(()=>act(guest,{type:'draw',source:'closed'}));
  }finally{store.close();}
});
test('only the creator can close a lobby; closing invalidates the invitation and frees its quota',async t=>{
  const {request,session}=await fixture(t),host=await session('Host'),guest=await session('Guest');
  const rooms=[];for(let i=0;i<3;i++)rooms.push((await request('/v1/rooms',{token:host.token,body:{}})).body);
  assert.equal((await request('/v1/rooms',{token:host.token,body:{}})).status,400);
  const room=rooms[0],path=`/v1/rooms/${room.code}`;
  const joined=(await request(path+'/join',{token:guest.token,body:{}})).body;
  const action={version:joined.version,requestId:randomUUID(),action:{type:'close'}};
  assert.equal((await request(path+'/actions',{token:guest.token,body:action})).status,400);
  assert.deepEqual((await request(path+'/actions',{token:host.token,body:action})).body,{closed:true,ackRequestId:action.requestId});
  assert.equal((await request(path,{token:guest.token})).status,410);
  assert.equal((await request(path+'/join',{token:guest.token,body:{}})).status,410);
  assert.equal((await request('/v1/rooms',{token:host.token,body:{}})).status,201);
});
