import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {createServer} from '../src/server.mjs';
import {card} from '../src/engine.mjs';
import {CLASSIC} from '../src/classic.mjs';

for(const size of [2,3,4,5,6]) test('complete '+size+'-seat HTTP match, scoring and next dealer',async t=>{
 const {server,store}=createServer({tickMs:0});await new Promise(r=>server.listen(0,'127.0.0.1',r));
 t.after(()=>new Promise(r=>{server.close(r);server.closeAllConnections()}));
 const base='http://127.0.0.1:'+server.address().port;
 async function req(path,p,body){
   const response=await fetch(base+path,{method:body?'POST':'GET',headers:{'Content-Type':'application/json',...(p?{Authorization:'Bearer '+p.token}:{})},body:body?JSON.stringify(body):undefined});
   const json=await response.json();assert.ok(response.ok,json.error);return json;
 }
 const players=[];for(let i=0;i<size;i++)players.push(await req('/v1/sessions',null,{name:'Player '+(i+1)}));
 let room=await req('/v1/rooms',players[0],{rules:CLASSIC});
 const path='/v1/rooms/'+room.code;
 async function act(p,action){room=await req(path+'/actions',p,{requestId:randomUUID(),version:room.version,action})}
 for(const p of players.slice(1)){room=await req(path+'/join',p,{});await act(players[0],{type:'approve',playerId:p.playerId})}
 for(const p of players)await act(p,{type:'ready',ready:true});
 await act(players[0],{type:'start'});
 // Relabel the shuffled deck once to give seat two a known opening run.
 // All subsequent turns use the authenticated HTTP API and all 52 cards stay distinct.
 const snapshot=store.get(room.code),g=snapshot.game,winner=players[1];
 const piles=[g.deck,g.discard,...Object.values(g.hands)],hand=g.hands[winner.playerId];
 for(let i=0;i<hand.length;i++){
   const want='0:S:'+(i+1),other=piles.find(p=>p.includes(want)),at=other.indexOf(want);
   [other[at],hand[i]]=[hand[i],other[at]];
 }
 store.transaction(()=>store.save(snapshot));
 for(let i=1;i<=size;i++){
   const p=players[i%size];await act(p,{type:'draw',source:'closed'});
   assert.equal(room.selfId,p.playerId);await act(p,{type:'discard',cardId:room.game.hand.at(-1)});
 }
 await act(winner,{type:'draw',source:'closed'});
 const finalDiscard=room.game.hand.at(-1);
 await act(winner,{type:'meld',cards:room.game.hand.slice(0,-1)});
 await act(winner,{type:'discard',cardId:finalDiscard});
 assert.equal(room.phase,'finished');assert.equal(room.game.winnerId,winner.playerId);
 let total=0;
 for(const p of players){const view=await req(path,p);total+=view.game.hand.reduce((sum,c)=>sum+Math.min(10,card(c).rank)*2,0)}
 assert.equal(room.game.totals[winner.playerId],total);
 await act(players[0],{type:'nextHand'});
 assert.equal(room.phase,'playing');assert.equal(room.game.turnId,players[2%size].playerId);
 assert.equal(room.game.totals[winner.playerId],total);assert.equal(room.game.melds.length,0);
});
