// Explicit staging acceptance exercise. Creates six synthetic guests and one room.
import { randomUUID } from 'node:crypto';
const origin=process.argv[2];
if(!origin)throw new Error('Usage: node server/scripts/smoke.mjs https://STAGING-ORIGIN');
const url=new URL(origin);
if(url.username || url.password || url.search || url.hash || !['','/'].includes(url.pathname) ||
  !(url.protocol==='https:' || (url.protocol==='http:' && ['localhost','127.0.0.1'].includes(url.hostname))))throw new Error('Use HTTPS or local loopback staging');
const times=[];
async function request(path,token,body) {
  const started=performance.now();
  const response=await fetch(new URL(path,url),{method:body?'POST':'GET',redirect:'error',signal:AbortSignal.timeout(30000),
    headers:{'Content-Type':'application/json',...(token?{Authorization:`Bearer ${token}`}:{})},...(body?{body:JSON.stringify(body)}:{})});
  const result=await response.json();times.push(performance.now()-started);
  if(!response.ok)throw new Error(`Staging request failed: HTTP ${response.status}`);
  return result;
}
const health=await request('/health');if(health.protocol!==2)throw new Error('Expected protocol 2');
const players=[];for(let i=0;i<6;i++)players.push(await request('/v1/sessions',null,{name:`Staging ${i+1}`}));
const host=players[0];let room=await request('/v1/rooms',host.token,{requestId:randomUUID()});
const path=`/v1/rooms/${room.code}`;
const action=async(player,move)=>room=await request(path+'/actions',player.token,{requestId:randomUUID(),version:room.version,action:move});
for(const player of players.slice(1))room=await request(path+'/join',player.token,{});
for(const player of players.slice(1))await action(host,{type:'approve',playerId:player.playerId});
for(const player of players)await action(player,{type:'ready',ready:true});
await action(host,{type:'start'});
for(let turn=0;turn<12;turn++) {
  const player=players.find(p=>p.playerId===room.game.turnId);
  room=await request(path,player.token);
  if(room.game.hand.length!==13)throw new Error('Expected 13 cards before draw');
  await action(player,{type:'draw',source:'closed'});
  if(room.game.hand.length!==14)throw new Error('Expected 14 cards after draw');
  await action(player,{type:'discard',cardId:room.game.hand.at(-1)});
  if(room.game.hand.length!==13)throw new Error('Expected 13 cards after discard');
}
while(room.phase==='playing')await action(players.find(p=>p.playerId===room.game.turnId),{type:'drop'});
if(room.phase!=='finished' || !room.game.winnerId)throw new Error('Expected final winner');
times.sort((a,b)=>a-b);
console.log(JSON.stringify({clients:6,completedTurns:12,requests:times.length,p50Ms:Math.round(times[Math.floor(times.length*.5)]),p95Ms:Math.round(times[Math.floor(times.length*.95)]),result:'passed',scope:'single local/staging room; not a capacity benchmark'}));
