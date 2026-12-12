import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join,dirname,basename,resolve} from 'node:path';
import {DatabaseSync} from 'node:sqlite';
import {Store,TURN_MS,RESTART_GRACE_MS,commandHash} from '../src/store.mjs';
import {assertCards,isWild,timeoutTurn,startRound} from '../src/engine.mjs';
import {createServer} from '../src/server.mjs';
import http from 'node:http';

function game(store,n=3){
  const players=Array.from({length:n},(_,i)=>store.authenticate(store.session(`Player${i}`).token));
  let room=store.create(players[0]);for(const p of players.slice(1))room=store.join(room.code,p);
  const act=(p,move,requestId=randomUUID(),version=room.version)=>room=store.action(room.code,p,{version,requestId,action:move});
  for(const p of players.slice(1))act(players[0],{type:'approve',playerId:p.id});
  for(const p of players)act(p,{type:'ready',ready:true});act(players[0],{type:'start'});
  return {players,act,get room(){return store.get(room.code);}};
}
const temp=()=>mkdtempSync(join(tmpdir(),'rummy-recovery-'));
function cleanup(dir){assert.equal(dirname(resolve(dir)),resolve(tmpdir()));assert.ok(basename(dir).startsWith('rummy-recovery-'));rmSync(dir,{recursive:true,force:true});}
test('one whole-turn deadline; drawing and reconnecting never extend it',()=>{
  let now=1700000000000;const store=new Store(':memory:',{clock:()=>now});
  try{
    const f=game(store),deadline=f.room.deadlineAt;assert.equal(deadline,now+TURN_MS);
    now+=30000;f.act(f.players[1],{type:'draw',source:'closed'});
    assert.equal(f.room.deadlineAt,deadline);store.join(f.room.code,f.players[1]);assert.equal(f.room.deadlineAt,deadline);
    now=deadline;const before=f.room;assert.deepEqual(store.expireTurns(),[before.code]);const after=f.room;
    assert.equal(after.version,before.version+1);assert.equal(after.game.hands[f.players[1].id].length,13);
    assert.equal(after.game.penalties[f.players[1].id],40);assert.equal(after.game.order[after.game.turn],f.players[2].id);
    assert.equal(after.deadlineAt,now+TURN_MS);assert.equal(after.lastEvent.kind,'turn_timed_out');assertCards(after.game);
    assert.deepEqual(store.expireTurns(),[]);
  }finally{store.close();}
});
test('timeout undoes an open draw exactly, preserving its former top card',()=>{
  const g=startRound(['a','b','c']),p=g.order[g.turn];
  const index=g.deck.findIndex(id=>!isWild(id,g.wildRank));const picked=g.deck.splice(index,1)[0];g.discard.push(picked);
  g.discard.pop();g.hands[p].push(picked);g.stage='discard';g.lastDraw={id:picked,source:'open'};assertCards(g);
  timeoutTurn(g);assert.equal(g.discard.at(-1),picked);assert.equal(g.hands[p].length,13);assert.equal(g.penalties[p],40);assertCards(g);
});
test('commands arriving at the deadline cannot bypass timeout enforcement',()=>{
  let now=1700000000000;const store=new Store(':memory:',{clock:()=>now});
  try{
    const f=game(store),before=f.room;now=before.deadlineAt;
    assert.throws(()=>f.act(f.players[1],{type:'draw',source:'closed'}),e=>e.status===409 && e.code==='STALE_VERSION');
    assert.equal(f.room.version,before.version+1);assert.equal(f.room.game.penalties[f.players[1].id],40);
  }finally{store.close();}
});
test('lost acknowledgements replay the latest snapshot without duplicating a draw',()=>{
  const store=new Store(':memory:');
  try{
    const f=game(store),id=randomUUID(),version=f.room.version,move={type:'draw',source:'closed'};
    const first=f.act(f.players[1],move,id,version),hand=[...first.game.hands[f.players[1].id]];
    const replay=f.act(f.players[1],move,id,version);assert.equal(replay.version,first.version);assert.deepEqual(replay.game.hands[f.players[1].id],hand);
    assert.throws(()=>f.act(f.players[1],{type:'discard',cardId:hand[0]},id,version),e=>e.code==='REQUEST_ID_REUSED');
    assert.deepEqual(f.room.game.hands[f.players[1].id],hand);
    assert.equal(commandHash({version,action:{source:'closed',type:'draw'}}),commandHash({version,action:move}));
  }finally{store.close();}
});
test('server restart after downtime grants grace without exposing or replacing cards',()=>{
  const dir=temp(),path=join(dir,'state.db');let now=1700000000000,store=new Store(path,{clock:()=>now});
  try{
    const f=game(store),before=f.room,code=before.code,player=f.players[1];
    f.act(player,{type:'draw',source:'closed'});const drawn=store.get(code),hand=[...drawn.game.hands[player.id]];
    store.close();now+=3600000;store=new Store(path,{clock:()=>now});
    const recovered=store.get(code);assert.equal(recovered.version,drawn.version+1);assert.equal(recovered.deadlineAt,now+RESTART_GRACE_MS);
    assert.equal(recovered.lastEvent.kind,'server_resumed');assert.deepEqual(recovered.game.hands[player.id],hand);assert.equal(recovered.game.dropped.length,0);
    assert.deepEqual(store.expireTurns(),[]);now=recovered.deadlineAt;store.expireTurns();assert.equal(store.get(code).game.hands[player.id].length,13);assertCards(store.get(code).game);
  }finally{store.close();cleanup(dir);}
});
test('all disconnected players progress by deadlines and the last remaining seat wins',()=>{
  let now=1700000000000;const store=new Store(':memory:',{clock:()=>now});
  try{
    const f=game(store,6),code=f.room.code;
    for(let i=0;i<5;i++){now=store.get(code).deadlineAt;store.expireTurns();}
    const finished=store.get(code);assert.equal(finished.phase,'finished');assert.equal(finished.deadlineAt,null);
    assert.equal(finished.game.winner,f.players[0].id);assert.equal(Object.values(finished.game.penalties).filter(p=>p===40).length,5);assertCards(finished.game);
    assert.equal(store.db.prepare('SELECT COUNT(*) n FROM room_events WHERE room_code=?').get(code).n,5);
  }finally{store.close();}
});
test('schema v1 migrates non-destructively and future schema versions are rejected',()=>{
  const dir=temp(),path=join(dir,'legacy.db');let store;
  try{
    const db=new DatabaseSync(path);db.exec(`CREATE TABLE players(id TEXT PRIMARY KEY,name TEXT NOT NULL,created_at INTEGER NOT NULL);
      INSERT INTO players VALUES('legacy','Legacy player',123);
      CREATE TABLE rooms(code TEXT PRIMARY KEY,host_id TEXT NOT NULL,version INTEGER NOT NULL,phase TEXT NOT NULL,updated_at INTEGER NOT NULL,state_json TEXT NOT NULL);
      CREATE TABLE actions(room_code TEXT NOT NULL,player_id TEXT NOT NULL,request_id TEXT NOT NULL,version INTEGER NOT NULL,type TEXT NOT NULL,created_at INTEGER NOT NULL,PRIMARY KEY(room_code,player_id,request_id));PRAGMA user_version=1;`);db.close();
    store=new Store(path);assert.equal(store.db.prepare('PRAGMA user_version').get().user_version,3);
    assert.equal(store.db.prepare('SELECT name FROM players WHERE id=?').get('legacy').name,'Legacy player');
    assert.ok(store.db.prepare('PRAGMA table_info(actions)').all().some(c=>c.name==='request_hash'));
    store.db.exec('PRAGMA user_version=999');store.close();store=null;assert.throws(()=>new Store(path),/newer/);
  }finally{store?.close();cleanup(dir);}
});
test('a lost close response can be retried after closure with the exact acknowledgement',async t=>{
  const {server}=createServer();await new Promise(r=>server.listen(0,'127.0.0.1',r));t.after(()=>new Promise(r=>{server.close(r);server.closeAllConnections();}));
  const base=`http://127.0.0.1:${server.address().port}`;
  const post=async(path,body,token)=>{const r=await fetch(base+path,{method:'POST',headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},body:JSON.stringify(body)});return {status:r.status,body:await r.json()};};
  const s=(await post('/v1/sessions',{name:'Owner'})).body,room=(await post('/v1/rooms',{},s.token)).body;
  const body={requestId:randomUUID(),version:room.version,action:{type:'close'}},path=`/v1/rooms/${room.code}/actions`;
  await post(path,body,s.token);const retry=await post(path,body,s.token);
  assert.equal(retry.status,200);assert.equal(retry.body.ackRequestId,body.requestId);assert.equal(retry.body.closed,true);
  const changed=await post(path,{...body,action:{type:'ready',ready:true}},s.token);assert.equal(changed.status,409);assert.equal(changed.body.code,'REQUEST_ID_REUSED');
});
test('room creation retries return one room even after a lost response or closure',async t=>{
  const {server,store}=createServer();await new Promise(r=>server.listen(0,'127.0.0.1',r));t.after(()=>new Promise(r=>{server.close(r);server.closeAllConnections();}));
  const base=`http://127.0.0.1:${server.address().port}`;
  const post=async(path,body,token)=>{const response=await fetch(base+path,{method:'POST',headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},body:JSON.stringify(body)});assert.ok(response.ok);return response.json();};
  const s=await post('/v1/sessions',{name:'Creator'}),body={requestId:randomUUID()};
  const first=await post('/v1/rooms',body,s.token),retry=await post('/v1/rooms',body,s.token);
  assert.equal(first.ackRequestId,body.requestId);assert.equal(retry.code,first.code);assert.equal(store.db.prepare('SELECT COUNT(*) n FROM rooms').get().n,1);
  await post(`/v1/rooms/${first.code}/actions`,{version:first.version,requestId:randomUUID(),action:{type:'close'}},s.token);
  const closed=await post('/v1/rooms',body,s.token);assert.equal(closed.closed,true);assert.equal(closed.ackRequestId,body.requestId);
});
test('the scheduler wakes a real pending long poll when a disconnected turn expires',async t=>{
  let now=1700000000000;
  const {server,store,changes}=createServer({clock:()=>now,turnMs:1000,tickMs:5});
  const f=game(store,2),code=f.room.code,host=f.players[0];
  const token='x'.repeat(43);
  // Install a test credential directly; production authentication still hashes it normally.
  const {createHash}=await import('node:crypto');store.db.prepare('INSERT INTO sessions VALUES(?,?,?)').run(createHash('sha256').update(token).digest('hex'),host.id,now+100000);
  await new Promise(r=>server.listen(0,'127.0.0.1',r));t.after(()=>new Promise(r=>{server.close(r);server.closeAllConnections();}));
  const waiting=new Promise(resolve=>changes.once('newListener',event=>{assert.equal(event,code);resolve();}));
  const response=fetch(`http://127.0.0.1:${server.address().port}/v1/rooms/${code}?after=${f.room.version}&wait=2`,{headers:{Authorization:`Bearer ${token}`}});
  await waiting;now=f.room.deadlineAt;
  const view=await (await response).json();assert.equal(view.phase,'finished');assert.equal(view.lastEvent.kind,'turn_timed_out');
  assert.equal(view.game.winnerId,host.id);assert.equal(view.players.find(p=>p.id===f.players[1].id).penalty,40);assert.equal(view.game.hand.length,13);assert.equal(view.game.hands,undefined);
});
test('legacy active snapshots recover with grace and old receipts never apply twice',()=>{
  const dir=temp(),path=join(dir,'old.db');const now=1700000000000;let store;
  try{
    const seed=new Store(':memory:',{clock:()=>now});const f=game(seed),snapshot=structuredClone(f.room),players=f.players;seed.close();
    delete snapshot.policy;delete snapshot.deadlineAt;delete snapshot.lastEvent;
    const db=new DatabaseSync(path);db.exec(`CREATE TABLE players(id TEXT PRIMARY KEY,name TEXT NOT NULL,created_at INTEGER NOT NULL);
      CREATE TABLE rooms(code TEXT PRIMARY KEY,host_id TEXT NOT NULL,version INTEGER NOT NULL,phase TEXT NOT NULL,updated_at INTEGER NOT NULL,state_json TEXT NOT NULL);
      CREATE TABLE actions(room_code TEXT NOT NULL,player_id TEXT NOT NULL,request_id TEXT NOT NULL,version INTEGER NOT NULL,type TEXT NOT NULL,created_at INTEGER NOT NULL,PRIMARY KEY(room_code,player_id,request_id));PRAGMA user_version=1;`);
    for(const p of players)db.prepare('INSERT INTO players VALUES(?,?,?)').run(p.id,p.name,now);
    db.prepare('INSERT INTO rooms VALUES(?,?,?,?,?,?)').run(snapshot.code,snapshot.hostId,snapshot.version,snapshot.phase,now,JSON.stringify(snapshot));
    const requestId=randomUUID();db.prepare('INSERT INTO actions VALUES(?,?,?,?,?,?)').run(snapshot.code,players[0].id,requestId,snapshot.version,'start',now);db.close();
    store=new Store(path,{clock:()=>now});const recovered=store.get(snapshot.code);
    assert.equal(recovered.deadlineAt,now+RESTART_GRACE_MS);assert.deepEqual(recovered.game.hands,snapshot.game.hands);
    assert.equal(recovered.version,snapshot.version+1);assert.equal(recovered.players.length,3);
    assert.throws(()=>store.action(snapshot.code,players[0],{version:snapshot.version-1,requestId,action:{type:'start'}}),e=>e.code==='LEGACY_RECEIPT');
    assert.deepEqual(store.get(snapshot.code).game.hands,snapshot.game.hands);
  }finally{store?.close();cleanup(dir);}
});
test('a real connection loss after a committed draw does not draw again on retry',async t=>{
  const {server,store}=createServer();await new Promise(r=>server.listen(0,'127.0.0.1',r));
  const f=game(store),player=f.players[1],token='z'.repeat(43),{createHash}=await import('node:crypto');
  store.db.prepare('INSERT INTO sessions VALUES(?,?,?)').run(createHash('sha256').update(token).digest('hex'),player.id,Date.now()+100000);
  let drop=true;
  const proxy=http.createServer((req,res)=>{
    const upstream=http.request({host:'127.0.0.1',port:server.address().port,path:req.url,method:req.method,headers:req.headers},reply=>{
      const parts=[];reply.on('data',c=>parts.push(c));reply.on('end',()=>{
        if(drop && req.method==='POST' && reply.statusCode===200){drop=false;res.destroy();return;}
        res.writeHead(reply.statusCode,reply.headers);res.end(Buffer.concat(parts));
      });
    });upstream.on('error',()=>res.destroy());req.pipe(upstream);
  });
  await new Promise(r=>proxy.listen(0,'127.0.0.1',r));
  t.after(async()=>{await new Promise(r=>{proxy.close(r);proxy.closeAllConnections();});await new Promise(r=>{server.close(r);server.closeAllConnections();});});
  const id=randomUUID(),body=JSON.stringify({requestId:id,version:f.room.version,action:{type:'draw',source:'closed'}});
  const send=()=>fetch(`http://127.0.0.1:${proxy.address().port}/v1/rooms/${f.room.code}/actions`,{method:'POST',headers:{Authorization:`Bearer ${token}`,'Content-Type':'application/json'},body});
  await assert.rejects(send());assert.equal(f.room.game.hands[player.id].length,14);
  const response=await send(),view=await response.json();assert.equal(response.status,200);assert.equal(view.ackRequestId,id);assert.equal(view.game.hand.length,14);
  assert.equal(store.db.prepare('SELECT COUNT(*) n FROM actions WHERE request_id=?').get(id).n,1);assertCards(f.room.game);
});
