import { randomInt } from 'node:crypto';

export const RULES = 'indian13-points-v1';
export class RuleError extends Error {}
export function requireRule(condition, message) { if (!condition) throw new RuleError(message); }
export const suits = ['S', 'H', 'C', 'D'];
export function card(id) {
  const parts = String(id).split(':');
  requireRule(parts.length === 3 && ['0', '1'].includes(parts[0]), 'Invalid card');
  const rank = Number(parts[2]);
  requireRule((suits.includes(parts[1]) && Number.isInteger(rank) && rank >= 1 && rank <= 13) || (parts[1] === 'J' && rank === 0), 'Invalid card');
  return { id, suit: parts[1], rank };
}
export function deck() {
  return [0, 1].flatMap(copy => [...suits.flatMap(suit => Array.from({length: 13}, (_, i) => `${copy}:${suit}:${i + 1}`)), `${copy}:J:0`]);
}
export function shuffle(cards) {
  const result = [...cards];
  for (let i = result.length - 1; i > 0; i--) { const j = randomInt(i + 1); [result[i], result[j]] = [result[j], result[i]]; }
  return result;
}
export const isWild = (id, wildRank) => { const c = card(id); return c.rank === 0 || c.rank === wildRank; };
export const value = (id, wildRank) => isWild(id, wildRank) ? 0 : Math.min(10, card(id).rank === 1 ? 10 : card(id).rank);
function run(cards, length) {
  if (cards.length < 2 || new Set(cards.map(c => c.suit)).size !== 1) return false;
  return [false, true].some(highAce => {
    const ranks = cards.map(c => c.rank === 1 && highAce ? 14 : c.rank).sort((a,b) => a-b);
    return new Set(ranks).size === ranks.length && ranks.at(-1) - ranks[0] + 1 <= length && length <= 13;
  });
}
export function meld(ids, wildRank) {
  if (!Array.isArray(ids) || ids.length < 3 || ids.length > 13 || new Set(ids).size !== ids.length) return null;
  const cards = ids.map(card);
  // A wild-rank card may keep its printed rank in a pure sequence.
  if (cards.every(c => c.rank !== 0) && run(cards, cards.length)) return { sequence: true, pure: true };
  const natural = cards.filter(c => c.rank !== 0 && c.rank !== wildRank);
  if (natural.length < 2) return null;
  if (run(natural, cards.length)) return { sequence: true, pure: false };
  if (cards.length <= 4 && new Set(natural.map(c => c.rank)).size === 1 && new Set(natural.map(c => c.suit)).size === natural.length) return { sequence: false, pure: false };
  return null;
}
export function validDeclaration(hand, groups, wildRank) {
  if (!Array.isArray(groups) || groups.length > 4 || hand.length !== 13) return false;
  if (!groups.every(g => Array.isArray(g) && g.every(c => typeof c === 'string'))) return false;
  const flat = groups.flat();
  if (flat.length !== 13 || new Set(flat).size !== 13 || flat.some(c => !hand.includes(c))) return false;
  const kinds = groups.map(g => meld(g, wildRank));
  return kinds.every(Boolean) && kinds.some(k => k.pure) && kinds.filter(k => k.sequence).length >= 2;
}
export function penalty(hand, wildRank) {
  requireRule(hand.length <= 13 && new Set(hand).size === hand.length, 'Invalid scoring hand');
  const n = hand.length, limit = 1 << n;
  const total = hand.reduce((sum,id) => sum + value(id,wildRank),0);
  const options = [], weights = new Int16Array(limit);
  let bestPure = 0;
  for (let mask = 1; mask < limit; mask++) {
    const ids = [];
    for (let i=0;i<n;i++) if (mask & (1 << i)) ids.push(hand[i]);
    weights[mask] = ids.reduce((sum,id) => sum + value(id,wildRank),0);
    if (ids.length < 3) continue;
    const kind = meld(ids,wildRank);
    if (kind) { options.push({mask,...kind}); if(kind.pure) bestPure = Math.max(bestPure,weights[mask]); }
  }
  // Flags: sequence count capped at two, plus whether a pure sequence exists.
  const states = new Uint8Array(limit); states[0] = 1;
  let result = total - bestPure;
  for (let mask=0;mask<limit;mask++) {
    if(!states[mask]) continue;
    if(states[mask] & (1 << 5)) result = Math.min(result,total - weights[mask]);
    for(const option of options) {
      if(mask & option.mask) continue;
      for(let flag=0;flag<6;flag++) if(states[mask] & (1 << flag)) {
        const sequences = Math.min(2,Math.floor(flag/2) + Number(option.sequence));
        const pure = (flag % 2) || option.pure;
        states[mask | option.mask] |= 1 << (sequences*2 + Number(Boolean(pure)));
      }
    }
  }
  return Math.min(80,Math.max(0,result));
}
export function startRound(playerIds) {
  requireRule(playerIds.length >= 2 && playerIds.length <= 6 && new Set(playerIds).size === playerIds.length,'A game needs 2–6 players');
  const cards = shuffle(deck()), indicator = cards.pop();
  const hands = Object.fromEntries(playerIds.map(id => [id,[]]));
  for(let i=0;i<13;i++) for(const id of playerIds) hands[id].push(cards.pop());
  const game = { rules: RULES, indicator, wildRank: card(indicator).rank || 1, hands, deck: cards, discard: [cards.pop()], order: playerIds, turn: 1 % playerIds.length, stage: 'draw', dropped: [], winner: null, penalties: {}, lastDraw: null };
  assertCards(game); return game;
}
export function assertCards(game) {
  const ids = [game.indicator,...game.deck,...game.discard,...Object.values(game.hands).flat()];
  requireRule(ids.length === 106 && new Set(ids).size === 106,'Card conservation failed');
}
function finish(game, winner) {
  game.winner = winner;
  for(const id of game.order) if(game.penalties[id] === undefined) game.penalties[id] = id === winner ? 0 : penalty(game.hands[id],game.wildRank);
}
function advance(game) {
  const remaining = game.order.filter(id => !game.dropped.includes(id));
  if(remaining.length === 1) { finish(game,remaining[0]); return; }
  do { game.turn = (game.turn + 1) % game.order.length; } while(game.dropped.includes(game.order[game.turn]));
  game.stage = 'draw'; game.lastDraw = null;
}
export function applyMove(game, playerId, move) {
  requireRule(!game.winner && game.order[game.turn] === playerId && !game.dropped.includes(playerId),'It is not your turn');
  const hand = game.hands[playerId];
  if(move.type === 'draw') {
    requireRule(game.stage === 'draw' && ['closed','open'].includes(move.source),'Choose a draw pile');
    if(move.source === 'open') {
      requireRule(game.discard.length > 0,'Discard pile is empty');
      requireRule(!isWild(game.discard.at(-1),game.wildRank),'A joker cannot be picked from the discard pile');
    } else if(game.deck.length === 0) {
      requireRule(game.discard.length > 1,'No cards available');
      const top = game.discard.pop(); game.deck = shuffle(game.discard); game.discard = [top];
    }
    const id = (move.source === 'open' ? game.discard : game.deck).pop();
    hand.push(id); game.stage = 'discard'; game.lastDraw = {id,source:move.source};
  } else if(move.type === 'discard' || move.type === 'declare') {
    requireRule(game.stage === 'discard' && hand.includes(move.cardId),'Choose a card from your hand after drawing');
    requireRule(!(game.lastDraw?.source === 'open' && game.lastDraw.id === move.cardId),'Cannot immediately return the card picked from the discard pile');
    const remaining = hand.filter(id => id !== move.cardId);
    const valid = move.type === 'declare' && validDeclaration(remaining,move.groups,game.wildRank);
    game.hands[playerId] = remaining; game.discard.push(move.cardId);
    if(valid) finish(game,playerId);
    else { if(move.type === 'declare') {game.dropped.push(playerId);game.penalties[playerId]=80;} advance(game); }
  } else if(move.type === 'drop') {
    requireRule(game.stage === 'draw','Drop before drawing');
    game.dropped.push(playerId); game.penalties[playerId] = 40; advance(game);
  } else requireRule(false,'Unknown move');
  assertCards(game); return game;
}
/** A timed-out turn is forfeited, without leaving a fourteenth card in the hand. */
export function timeoutTurn(game) {
  requireRule(!game.winner,'Round already finished');
  const playerId=game.order[game.turn],hand=game.hands[playerId];
  if(game.stage==='discard') {
    requireRule(hand.length===14 && game.lastDraw && hand.includes(game.lastDraw.id),'Invalid interrupted turn');
    const index=hand.indexOf(game.lastDraw.id);hand.splice(index,1);
    if(game.lastDraw.source==='open')game.discard.push(game.lastDraw.id);
    else {game.deck.push(game.lastDraw.id);game.deck=shuffle(game.deck);}
    game.stage='draw';game.lastDraw=null;
  }
  applyMove(game,playerId,{type:'drop'});
  return playerId;
}
