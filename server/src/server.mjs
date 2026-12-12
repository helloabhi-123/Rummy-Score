import http from 'node:http';
import { EventEmitter } from 'node:events';
import { mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { pathToFileURL, fileURLToPath } from 'node:url';
import { Store } from './store.mjs';
import { requireRule, RuleError } from './engine.mjs';
import { RateLimits, clientAddress } from './security.mjs';

async function readJson(request) {
  let size=0, chunks=[];
  for await(const chunk of request) {size+=chunk.length;requireRule(size<=16384,'Request too large');chunks.push(chunk);}
  requireRule(String(request.headers['content-type']||'').startsWith('application/json'),'Send application/json');
  const body=JSON.parse(Buffer.concat(chunks).toString('utf8'));
  requireRule(body && !Array.isArray(body) && typeof body==='object','Send a JSON object');return body;
}
export function createServer({database=':memory:',clock=Date.now,turnMs,restartGraceMs,tickMs=1000,trustLoopbackProxy=false,maxPolls=256}={}) {
  if(database!==':memory:') mkdirSync(dirname(resolve(database)),{recursive:true});
  const store=new Store(database,{clock,turnMs,restartGraceMs}), changes=new EventEmitter(), seen=new Map(), limits=new RateLimits(clock), polls=new Map();
  let activePolls=0, schedulerHealthy=true, lastMaintenance=clock();
  changes.setMaxListeners(12); // Six seats, at most two pending polls per player.
  const server=http.createServer(async(req,res)=>{
    const send=(status,body)=>{if(!res.destroyed && !res.writableEnded){res.writeHead(status,{'Content-Type':'application/json','Cache-Control':'no-store','X-Content-Type-Options':'nosniff'});res.end(JSON.stringify(body));}};
    try {
      const url=new URL(req.url,'http://localhost');
      if(req.method==='GET' && url.pathname==='/health'){
        let healthy=schedulerHealthy;try{store.db.prepare('SELECT 1').get();}catch{healthy=false;}
        send(healthy?200:503,{status:healthy?'ok':'unavailable',protocol:2});return;
      }
      let ip;try{ip=clientAddress(req,trustLoopbackProxy);}catch{send(400,{error:'Invalid proxy configuration'});return;}
      if(!limits.take(`all:${ip}`,240) || (req.method==='POST' && !limits.take(`post:${ip}`,120)) ||
        (url.pathname==='/v1/sessions' && req.method==='POST' && !limits.take(`session:${ip}`,30))) {
        res.setHeader('Retry-After','60');send(429,{error:'Too many requests. Wait a minute.',code:'RATE_LIMITED'});return;
      }
      // No browser-based client is supported; refuse cross-origin browser requests.
      if(req.headers.origin){send(403,{error:'Browser requests are not supported'});return;}
      if(req.method==='POST' && url.pathname==='/v1/sessions'){send(201,{...store.session((await readJson(req)).name),protocol:2});return;}
      let player;
      try {player=store.authenticate(req.headers.authorization?.replace(/^Bearer /,''));}
      catch(e) {
        if(!(e instanceof RuleError))throw e;
        send(401,{error:'Session expired. Create a new player session.',code:'SESSION_EXPIRED'});return;
      }
      for(const [id,at] of seen)if(clock()-at>60000)seen.delete(id);
      if(seen.size<10000 || seen.has(player.id))seen.set(player.id,clock());
      if(url.pathname==='/v1/profile') {
        if(req.method==='GET'){send(200,{name:player.name,avatar:player.avatar});return;}
        if(req.method==='POST') {
          const {name,avatar,changed}=store.updateProfile(player,await readJson(req));
          for(const code of changed)changes.emit(code);
          send(200,{name,avatar});return;
        }
        send(405,{error:'Method not allowed'});return;
      }
      if(req.method==='POST' && url.pathname==='/v1/rooms') {
        const body=await readJson(req),room=store.create(player,body.requestId??null,body.rules);
        const view=room.phase==='closed'||clock()-room.updatedAt>=86400000 ? {closed:true}:store.view(room,player.id,seen);
        send(201,{...view,...(body.requestId?{ackRequestId:body.requestId}:{})});return;
      }
      const match=url.pathname.match(/^\/v1\/rooms\/([A-Z2-9]{6})(?:\/(join|actions))?$/);
      if(!match){send(404,{error:'Endpoint not found'});return;}
      const [,code,operation]=match;
      if(req.method==='POST' && operation) {
        const body=await readJson(req),before=store.db.prepare('SELECT version FROM rooms WHERE code=?').get(code)?.version;
        try {
          const room=operation==='join' ? store.join(code,player) : store.action(code,player,body);
          const ack=operation==='actions'?{ackRequestId:body.requestId}:{};
          // A replay can outlive room closure or removal. Acknowledge it without leaking a view.
          const view=room.phase==='closed'||clock()-room.updatedAt>=86400000 ? {closed:true} : !room.players.some(p=>p.id===player.id)?{left:true}:store.view(room,player.id,seen);
          send(200,{...view,...ack});return;
        } finally {
          if(store.db.prepare('SELECT version FROM rooms WHERE code=?').get(code)?.version!==before)changes.emit(code);
        }
      }
      if(req.method==='GET' && !operation) {
        for(const changed of store.expireTurns(code))changes.emit(changed);
        const room=store.get(code);store.view(room,player.id,seen);
        const after=Number(url.searchParams.get('after')??-1), wait=Math.min(20,Math.max(0,Number(url.searchParams.get('wait')??0)||0));
        if(room.version!==after || !wait){send(200,store.view(room,player.id,seen));return;}
        if(activePolls>=maxPolls || (polls.get(player.id)||0)>=2){
          res.setHeader('Retry-After','2');send(429,{error:'Too many pending requests',code:'POLL_LIMIT'});return;
        }
        activePolls++;polls.set(player.id,(polls.get(player.id)||0)+1);
        let released=false;
        const release=()=>{if(released)return;released=true;activePolls--;const count=polls.get(player.id)-1;if(count)polls.set(player.id,count);else polls.delete(player.id);};
        const done=()=>{
          release();
          clearTimeout(timer);changes.off(code,done);res.off('close',cleanup);
          if(res.destroyed)return;
          try {send(200,store.view(store.get(code),player.id,seen));} catch(e){send(e instanceof RuleError ? e.status||400 : 500,{error:e instanceof RuleError ? e.message : 'Game service error',code:e instanceof RuleError?e.code:undefined});}
        };
        const cleanup=()=>{release();clearTimeout(timer);changes.off(code,done);};
        const timer=setTimeout(done,wait*1000);changes.on(code,done);res.once('close',cleanup);return;
      }
      send(405,{error:'Method not allowed'});
    } catch(e) {send(e instanceof RuleError ? e.status||400 : e instanceof SyntaxError ? 400 : 500,{error:e instanceof SyntaxError ? 'Invalid JSON' : e instanceof RuleError ? e.message : 'Game service error',code:e instanceof RuleError?e.code:undefined});}
  });
  server.requestTimeout=30000;server.headersTimeout=10000;server.maxHeadersCount=40;server.maxConnections=512;
  server.setTimeout(35000,socket=>socket.destroy());
  const ticker=tickMs>0?setInterval(()=>{
    try{
      for(const code of store.expireTurns())changes.emit(code);
      if(clock()-lastMaintenance>=3600000){store.prune();lastMaintenance=clock();}
      schedulerHealthy=true;
    }catch{schedulerHealthy=false;console.error('Turn scheduler or maintenance could not update the database');}
  },tickMs):null;
  ticker?.unref();
  server.on('close',()=>{if(ticker)clearInterval(ticker);changes.removeAllListeners();store.close();});
  return {server,store,changes};
}
if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href) {
  const trustLoopbackProxy=process.env.RUMMY_TRUST_LOOPBACK_PROXY==='true';
  const {server}=createServer({database:process.env.RUMMY_DATABASE||fileURLToPath(new URL('../var/rummy.db',import.meta.url)),trustLoopbackProxy});
  const port=Number(process.env.PORT||8080),host=process.env.HOST||'127.0.0.1';
  if(trustLoopbackProxy && !['127.0.0.1','::1'].includes(host))throw new Error('Trusted proxy mode requires a loopback bind');
  server.listen(port,host,()=>console.log(`Rummy service listening on ${host}:${port}`));
  for(const signal of ['SIGTERM','SIGINT']) process.on(signal,()=>{
    server.close();server.closeIdleConnections();
    setTimeout(()=>server.closeAllConnections(),25000).unref();
  });
}
