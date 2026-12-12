import { requireRule, suits, card, shuffle } from './engine.mjs';

export const CLASSIC = 'classic-rum-v1';
export function dealClassic(order, dealer = 0, totals = {}, pack = null) {
  const count = order.length;
  requireRule(count >= 2 && count <= 6, 'A room needs two to six players');
  const deck = pack ?? shuffle(suits.flatMap(s => Array.from({length:13}, (_,i) => `0:${s}:${i+1}`)));
  const hands = Object.fromEntries(order.map(id => [id, []]));
  for(let n=0;n<(count===2?10:count<=4?7:6);n++)
    for(let seat=1;seat<=count;seat++) hands[order[(dealer+seat)%count]].push(deck.pop());
  return {order,dealer,turn:(dealer+1)%count,deck,hands,discard:[deck.pop()],stage:'draw',melds:[],
    playedBefore:{},playedThisTurn:false,picked:null,winner:null,dropped:[],penalties:{},totals:{...totals}};
}
function valid(ids) {
  if(ids.length<3 || new Set(ids).size!==ids.length)return false;
  const cards=ids.map(card).sort((a,b)=>a.rank-b.rank);
  return cards.every(c=>c.rank===cards[0].rank) ||
    cards.every((c,i)=>c.suit===cards[0].suit && c.rank===cards[0].rank+i);
}
export function classicMove(g,id,m) {
  requireRule(!g.winner && g.order[g.turn]===id,'Wait for your turn');
  const hand=g.hands[id];
  if(m.type==='draw') {
    requireRule(g.stage==='draw' && ['closed','open'].includes(m.source),'Choose one pile to draw from');
    if(m.source==='closed' && !g.deck.length)g.deck=g.discard.splice(0).reverse();
    const pile=m.source==='closed'?g.deck:g.discard;
    requireRule(pile.length,'That pile is empty');
    const drawn=pile.pop();hand.push(drawn);g.picked=m.source==='open'?drawn:null;g.stage='discard';return;
  }
  requireRule(g.stage==='discard','Draw a card first');
  if(m.type==='discard') {
    requireRule(hand.includes(m.cardId) && m.cardId!==g.picked,'Choose a card other than the discard you just picked up');
    hand.splice(hand.indexOf(m.cardId),1);g.discard.push(m.cardId);
  } else {
    requireRule(['meld','layoff'].includes(m.type),'Choose meld, lay off or discard');
    const ids=m.cards;
    requireRule(Array.isArray(ids) && ids.length && new Set(ids).size===ids.length && ids.every(c=>hand.includes(c)),'Select cards from your hand');
    const target=m.type==='meld'?[]:g.melds[m.index];
    requireRule(Array.isArray(target) && valid([...target,...ids]),'These cards do not form a set or same-suit sequence');
    if(m.type==='meld')g.melds.push(target);
    target.push(...ids);for(const c of ids)hand.splice(hand.indexOf(c),1);
    g.playedThisTurn=true;
  }
  if(!hand.length) {
    g.winner=id;g.double=!g.playedBefore[id];
    for(const p of g.order)g.penalties[p]=g.hands[p].reduce((sum,c)=>sum+Math.min(10,card(c).rank),0)*(g.double?2:1);
    g.totals[id]=(g.totals[id]??0)+Object.values(g.penalties).reduce((a,b)=>a+b,0);return;
  }
  if(m.type==='discard') {
    if(g.playedThisTurn)g.playedBefore[id]=true;
    g.playedThisTurn=false;g.picked=null;g.stage='draw';g.turn=(g.turn+1)%g.order.length;
  }
}
