import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, rmSync, existsSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join, resolve, dirname, basename } from 'node:path';
import { randomUUID } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';
import { RateLimits, clientAddress } from '../src/security.mjs';
import { Store } from '../src/store.mjs';
import { createServer } from '../src/server.mjs';
import { snapshot, verifySnapshot } from '../scripts/snapshot.mjs';

test('rate buckets expire, remain bounded and fail closed at capacity',()=>{
  let now=0;const limits=new RateLimits(()=>now,2);
  assert.equal(limits.take('a',2),true);assert.equal(limits.take('a',2),true);
  assert.equal(limits.take('a',2),false);assert.equal(limits.take('b',1),true);
  assert.equal(limits.take('c',1),false);assert.equal(limits.buckets.size,2);
  now=60000;assert.equal(limits.take('c',1),true);assert.equal(limits.buckets.size,1);
});

test('proxy identity is accepted only from explicit loopback edge; XFF is ignored',()=>{
  const req={socket:{remoteAddress:'203.0.113.4'},headers:{'x-rummy-client-ip':'198.51.100.8','x-forwarded-for':'spoof'}};
  assert.equal(clientAddress(req,true),'203.0.113.4');
  req.socket.remoteAddress='127.0.0.1';assert.equal(clientAddress(req),'127.0.0.1');
  assert.equal(clientAddress(req,true),'198.51.100.8');
  req.headers['x-rummy-client-ip']='198.51.100.8, 127.0.0.1';assert.throws(()=>clientAddress(req,true));
});

async function fixture(t,options={}) {
  const service=createServer(options);await new Promise(r=>service.server.listen(0,'127.0.0.1',r));
  t.after(()=>new Promise(r=>{service.server.close(r);service.server.closeAllConnections();}));
  const base=`http://127.0.0.1:${service.server.address().port}`;
  const request=async(path,{token,body,headers={},...opts}={})=>fetch(base+path,{method:body?'POST':'GET',...opts,headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`} : {}),...headers},...(body?{body:JSON.stringify(body)}:{})});
  return {...service,request};
}

test('HTTP session creation quota cannot be bypassed by spoofing forwarding headers',async t=>{
  const {request,store}=await fixture(t);
  for(let i=0;i<30;i++)assert.equal((await request('/v1/sessions',{body:{name:'Test'},headers:{'X-Forwarded-For':`198.51.100.${i}`,'X-Rummy-Client-IP':`198.51.100.${i}`}})).status,201);
  const blocked=await request('/v1/sessions',{body:{name:'Test'}});
  assert.equal(blocked.status,429);assert.equal(blocked.headers.get('Retry-After'),'60');
  assert.equal(store.db.prepare('SELECT COUNT(*) n FROM players').get().n,30);
});

test('GET guessing is throttled and browser requests are rejected without a session',async t=>{
  const {request}=await fixture(t);
  assert.equal((await request('/v1/sessions',{body:{name:'Test'},headers:{Origin:'https://other.invalid'}})).status,403);
  for(let i=0;i<239;i++)assert.equal((await request('/v1/rooms/ABC234')).status,401);
  assert.equal((await request('/v1/rooms/ABC234')).status,429);
});

test('pending poll cap releases capacity when a client disconnects',async t=>{
  const {request,store,changes}=await fixture(t,{maxPolls:1});
  const session=store.session('Host'),player=store.authenticate(session.token),room=store.create(player);
  const controller=new AbortController();
  const waiting=request(`/v1/rooms/${room.code}?after=1&wait=20`,{token:session.token,signal:controller.signal}).catch(()=>null);
  for(let i=0;i<100 && changes.listenerCount(room.code)===0;i++)await new Promise(r=>setTimeout(r,5));
  assert.equal(changes.listenerCount(room.code),1);
  const second=await request(`/v1/rooms/${room.code}?after=1&wait=20`,{token:session.token});
  assert.equal(second.status,429);controller.abort();await waiting;
  for(let i=0;i<100 && changes.listenerCount(room.code)!==0;i++)await new Promise(r=>setTimeout(r,5));
  assert.equal(changes.listenerCount(room.code),0);
  assert.equal((await request(`/v1/rooms/${room.code}`,{token:session.token})).status,200);
});

test('scheduler failure makes health unavailable and a later successful tick recovers it',async t=>{
  const {request,store}=await fixture(t,{tickMs:10});
  const original=store.expireTurns.bind(store);store.expireTurns=()=>{throw new Error('Simulated database fault');};
  await new Promise(r=>setTimeout(r,25));assert.equal((await request('/health')).status,503);
  store.expireTurns=original;await new Promise(r=>setTimeout(r,25));assert.equal((await request('/health')).status,200);
});

test('authentication storage faults return a retryable server error, not an expired session',async t=>{
  const {request,store}=await fixture(t);
  store.authenticate=()=>{throw new Error('Private database fault details');};
  const response=await request('/v1/rooms/ABC234',{token:'test'});
  assert.equal(response.status,500);
  assert.deepEqual(await response.json(),{error:'Game service error'});
});

test('retention removes old room receipts together, preserves newer deduplication and live players',()=>{
  let now=1700000000000;const store=new Store(':memory:',{clock:()=>now});
  try {
    const oldSession=store.session('Old'),old=store.authenticate(oldSession.token),oldRoom=store.create(old,randomUUID());
    store.action(oldRoom.code,old,{version:1,requestId:randomUUID(),action:{type:'close'}});
    now+=31*86400000;
    const fresh=store.authenticate(store.session('Fresh').token),id=randomUUID(),room=store.create(fresh,id);
    store.prune();
    assert.equal(store.db.prepare('SELECT COUNT(*) n FROM rooms').get().n,1);
    assert.equal(store.db.prepare('SELECT COUNT(*) n FROM players').get().n,1);
    assert.equal(store.db.prepare('SELECT COUNT(*) n FROM actions').get().n,0);
    assert.equal(store.create(fresh,id).code,room.code);
    assert.equal(store.db.prepare('PRAGMA foreign_key_check').all().length,0);
  } finally {store.close();}
});

test('online WAL backup restores exact cards and receipts without overwriting files',async()=>{
  const dir=mkdtempSync(join(tmpdir(),'rummy-ops-'));
  let store;
  try {
    const path=join(dir,'live.db'),copy=join(dir,'backup.db'),restored=join(dir,'restored.db');
    store=new Store(path);const host=store.authenticate(store.session('Host').token),peerSession=store.session('Peer'),peer=store.authenticate(peerSession.token);
    let room=store.create(host,randomUUID());room=store.join(room.code,peer);
    const act=(p,action)=>room=store.action(room.code,p,{version:room.version,requestId:randomUUID(),action});
    act(host,{type:'approve',playerId:peer.id});act(host,{type:'ready',ready:true});act(peer,{type:'ready',ready:true});act(host,{type:'start'});
    const drawBody={version:room.version,requestId:randomUUID(),action:{type:'draw',source:'closed'}};
    room=store.action(room.code,peer,drawBody);
    const before=JSON.stringify(room.game),receipts=store.db.prepare('SELECT COUNT(*) n FROM actions').get().n;
    await snapshot(path,copy);await snapshot(copy,restored);verifySnapshot(restored);
    const db=new DatabaseSync(restored,{readOnly:true});
    try {assert.equal(JSON.stringify(JSON.parse(db.prepare('SELECT state_json FROM rooms').get().state_json).game),before);assert.equal(db.prepare('SELECT COUNT(*) n FROM actions').get().n,receipts);}finally{db.close();}
    const recovered=new Store(restored);
    try {
      const player=recovered.authenticate(peerSession.token);
      const replay=recovered.action(room.code,player,drawBody);
      assert.equal(JSON.stringify(replay.game),before);
      assert.equal(replay.game.hands[peer.id].length,14);
      assert.equal(recovered.db.prepare('SELECT COUNT(*) n FROM actions').get().n,receipts);
    } finally {recovered.close();}
    await assert.rejects(snapshot(path,copy));await assert.rejects(snapshot(path,path));
    assert.equal(existsSync(copy),true);
  } finally {
    store?.close();assert.equal(dirname(resolve(dir)),resolve(tmpdir()));assert.ok(basename(dir).startsWith('rummy-ops-'));rmSync(dir,{recursive:true,force:true});
  }
});
