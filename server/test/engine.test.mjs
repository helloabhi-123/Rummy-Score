import test from 'node:test';
import assert from 'node:assert/strict';
import { deck, meld, penalty, validDeclaration, startRound, applyMove, assertCards } from '../src/engine.mjs';
const groups = [ ['0:S:1','0:S:2','0:S:3'], ['0:H:4','0:H:5','0:H:6'], ['0:S:7','0:H:7','0:D:7'], ['0:C:9','0:C:10','0:C:11','0:C:12'] ];
test('two decks have 106 distinct physical cards; all player counts conserve cards',()=>{
  assert.equal(deck().length,106);assert.equal(new Set(deck()).size,106);
  for(let n=2;n<=6;n++){const g=startRound(Array.from({length:n},(_,i)=>`p${i}`));assertCards(g);assert.ok(Object.values(g.hands).every(h=>h.length===13));}
});
test('pure, impure, ace and duplicate-suit meld rules',()=>{
  assert.equal(meld(['0:S:12','0:S:13','0:S:1'],5)?.pure,true);
  assert.equal(meld(['0:S:1','0:S:2','0:S:3'],2)?.pure,true);
  assert.equal(meld(['0:S:13','0:S:1','0:S:2'],5),null);
  assert.equal(meld(['0:S:8','0:S:10','0:J:0'],5)?.sequence,true);
  assert.equal(meld(['0:S:7','1:S:7','0:H:7'],5),null);
  assert.equal(meld(['0:S:7','0:H:7','0:J:0'],5)?.sequence,false);
  assert.equal(meld(['0:J:0','1:J:0','0:H:7'],5),null);
});
test('declarations require exact owned cards, a pure sequence and two sequences',()=>{
  assert.equal(validDeclaration(groups.flat(),groups,13),true);
  assert.equal(validDeclaration(groups.flat(),[...groups,groups[0]],13),false);
  assert.equal(validDeclaration(groups.flat(),[...groups.slice(0,3),['1:C:9','0:C:10','0:C:11','0:C:12']],13),false);
  const noSequences=[['0:S:2','0:H:2','0:D:2'],['0:S:4','0:H:4','0:D:4'],['0:S:6','0:H:6','0:D:6'],['0:S:8','0:H:8','0:D:8','0:C:8']];
  assert.equal(validDeclaration(noSequences.flat(),noSequences,13),false);
});
test('optimal penalty excludes qualified melds, counts jokers as zero, caps at 80',()=>{
  assert.equal(penalty(groups.flat(),13),0);
  const cards=['0:S:1','0:H:3','0:D:5','0:C:7','0:S:9','0:H:11','0:D:13','1:C:1','1:S:3','1:H:5','1:D:7','1:C:9','1:S:11'];
  assert.equal(penalty(cards,2),80);
  assert.equal(penalty(['0:J:0','1:J:0','0:H:5'],5),0);
  const pureOnly=[...groups[0], '0:S:8','0:H:8','0:D:8','0:S:10','0:H:10','0:D:10','0:S:12','0:H:12','0:D:12','0:C:5'];
  assert.equal(penalty(pureOnly,13),80);
});
test('turn validation, draw/discard and recycling retain all cards across six clients',()=>{
  const g=startRound(['a','b','c','d','e','f']);
  assert.throws(()=>applyMove(g,'a',{type:'draw',source:'closed'}),/turn/);
  for(let i=0;i<100;i++){
    const id=g.order[g.turn];applyMove(g,id,{type:'draw',source:'closed'});
    assert.equal(g.hands[id].length,14);
    assert.throws(()=>applyMove(g,id,{type:'draw',source:'closed'}));
    applyMove(g,id,{type:'discard',cardId:g.hands[id].at(-1)});assert.equal(g.hands[id].length,13);assertCards(g);
  }
});
test('drops finish when one player remains and invalid moves cannot drop cards',()=>{
  const g=startRound(['a','b','c']);
  assert.throws(()=>applyMove(g,'b',{type:'discard',cardId:'0:S:1'}));assertCards(g);
  applyMove(g,'b',{type:'drop'});applyMove(g,'c',{type:'drop'});
  assert.equal(g.winner,'a');assert.deepEqual(g.penalties,{b:40,c:40,a:0});assertCards(g);
});
test('valid declarations finish a round; invalid declarations get 80 and leave play',()=>{
  for(const valid of [true,false]){
    const g=startRound(['a','b','c']),winning=groups.flat(),discard='1:S:13';
    const used=new Set([...winning,discard]);const rest=deck().filter(id=>!used.has(id));
    g.indicator='0:D:13';rest.splice(rest.indexOf(g.indicator),1);g.wildRank=13;
    g.hands={a:rest.splice(0,13),b:[...winning,discard],c:rest.splice(0,13)};g.deck=rest;g.discard=[];g.stage='discard';g.lastDraw={id:discard,source:'closed'};
    applyMove(g,'b',{type:'declare',cardId:discard,groups:valid?groups:[]});assertCards(g);
    if(valid){assert.equal(g.winner,'b');assert.equal(g.penalties.b,0);}else{assert.equal(g.winner,null);assert.equal(g.penalties.b,80);assert.equal(g.order[g.turn],'c');}
  }
});
