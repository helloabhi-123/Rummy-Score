import test from 'node:test';
import assert from 'node:assert/strict';
import {dealClassic,classicMove,CLASSIC} from '../src/classic.mjs';
import {Store} from '../src/store.mjs';
import {randomUUID} from 'node:crypto';
import {card} from '../src/engine.mjs';

for(const n of [2,3,4,5,6]) test(n+' players deal and take turns clockwise through room actions',()=>{
 const s=new Store(':memory:');
 try {
 const players=Array.from({length:n},(_,i)=>s.authenticate(s.session('Seat '+i).token));
 let room=s.create(players[0],null,CLASSIC);
 const act=(p,action)=>room=s.action(room.code,p,{requestId:randomUUID(),version:room.version,action});
 for(const p of players.slice(1)){room=s.join(room.code,p);act(players[0],{type:'approve',playerId:p.id});}
 for(const p of players)act(p,{type:'ready',ready:true});
 act(players[0],{type:'start'});
 const count=n===2?10:n<=4?7:6;
 for(let i=1;i<=2*n;i++){
 const p=players[i%n],v=s.view(room,p.id);
 assert.equal(v.game.turnId,p.id);assert.equal(v.game.hand.length,count);assert.equal(room.deadlineAt,null);
 assert.throws(()=>act(players[(i+1)%n],{type:'draw',source:'closed'}));
 act(p,{type:'draw',source:'open'});
 assert.throws(()=>act(p,{type:'discard',cardId:room.game.picked}));
 act(p,{type:'discard',cardId:room.game.hands[p.id].find(c=>c!==room.game.picked)});
 assert.equal(new Set([...room.game.deck,...room.game.discard,...Object.values(room.game.hands).flat()]).size,52);
 }
 }finally{s.close()}
});
test('going rummy with meld and layoff pays double; earlier meld pays ordinary points',()=>{
 for(const prior of [false,true]){
 const g=dealClassic(['a','b']);g.stage='discard';g.hands={a:['0:H:1','0:D:13'],b:['0:C:1','0:C:2','0:C:3','0:S:7']};
 g.playedBefore.b=prior;g.melds=[['0:C:7','0:D:7','0:H:7']];
 assert.throws(()=>classicMove(g,'b',{type:'meld',cards:['0:C:1','0:C:2','0:S:7']}));
 classicMove(g,'b',{type:'meld',cards:g.hands.b.slice(0,3)});
 classicMove(g,'b',{type:'layoff',index:0,cards:['0:S:7']});
 assert.equal(g.winner,'b');assert.equal(g.totals.b,prior?11:22);
 }
});
test('empty stock flips discard in order and winning discard scores pips',()=>{
 const g=dealClassic(['a','b']);g.deck=[];g.discard=['0:S:3','0:H:4','0:D:4'];g.hands.b=['0:S:1','0:S:2','0:D:10'];
 classicMove(g,'b',{type:'draw',source:'closed'});assert.equal(g.hands.b.at(-1),'0:S:3');
 classicMove(g,'b',{type:'meld',cards:['0:S:1','0:S:2','0:S:3']});classicMove(g,'b',{type:'discard',cardId:'0:D:10'});
 assert.equal(g.winner,'b');assert.equal(g.totals.b,2*g.hands.a.reduce((s,c)=>s+Math.min(10,card(c).rank),0));
});
test('meld boundaries and rejecting illegal actions preserve the hand',()=>{
 const g=dealClassic(['a','b']);g.stage='discard';
 g.hands.b=['0:S:13','0:S:1','0:S:2','0:H:3','0:D:3','0:C:3','0:S:3','0:D:9'];
 for(const cards of [['0:S:13','0:S:1','0:S:2'],['0:S:1','0:S:2','0:H:3'],['0:H:3','0:H:3','0:D:3']]){
   const before=JSON.stringify(g);assert.throws(()=>classicMove(g,'b',{type:'meld',cards}));assert.equal(JSON.stringify(g),before);
 }
 classicMove(g,'b',{type:'meld',cards:['0:H:3','0:D:3','0:C:3']});
 classicMove(g,'b',{type:'layoff',index:0,cards:['0:S:3']});
 assert.equal(g.melds[0].length,4);
 assert.throws(()=>classicMove(g,'b',{type:'layoff',index:0,cards:['0:D:9']}));
 assert.throws(()=>classicMove(g,'b',{type:'draw',source:'open'}));
});
