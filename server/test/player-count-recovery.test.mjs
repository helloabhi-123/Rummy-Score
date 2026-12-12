import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {Store} from '../src/store.mjs';
import {assertCards} from '../src/engine.mjs';

for(const count of [2,3,4,5,6]) {
    test(`${count} players: timeout, invalid declaration and drops retain legal turns and cards`,()=>{
        let now=Date.now();
        const store=new Store(':memory:',{clock:()=>now});
        try {
            const players=Array.from({length:count},(_,i)=>store.authenticate(store.session(`Recovery seat ${i+1}`).token));
            let room=store.create(players[0]);
            function action(player,move) {
                room=store.action(room.code,player,{requestId:randomUUID(),version:room.version,action:move});
                assertCardsIfPlaying();
            }
            function assertCardsIfPlaying() { if(room.game)assertCards(room.game); }
            for(const player of players.slice(1)) {
                room=store.join(room.code,player);
                action(players[0],{type:'approve',playerId:player.id});
            }
            for(const player of players)action(player,{type:'ready',ready:true});
            action(players[0],{type:'start'});
            const timedOut=players[1];
            action(timedOut,{type:'draw',source:'closed'});
            assert.equal(room.game.hands[timedOut.id].length,14);
            now=room.deadlineAt;
            store.expireTurns(room.code);
            room=store.get(room.code);
            assert.equal(room.game.penalties[timedOut.id],40);
            assert.equal(room.game.hands[timedOut.id].length,13);
            assertCards(room.game);
            assert.throws(()=>store.action(room.code,players[1],{
                requestId:randomUUID(),version:room.version,action:{type:'configure',playerLimit:count}
            }),/Lobby is locked/);
            if(count>2) {
                const invalid=players[2];
                assert.equal(room.game.order[room.game.turn],invalid.id);
                action(invalid,{type:'draw',source:'closed'});
                action(invalid,{type:'declare',cardId:room.game.hands[invalid.id].at(-1),groups:[]});
                assert.equal(room.game.penalties[invalid.id],80);
            }
            while(room.phase==='playing') {
                const active=players.find(player=>player.id===room.game.order[room.game.turn]);
                assert.ok(!room.game.dropped.includes(active.id));
                action(active,{type:'drop'});
                assert.equal(room.game.penalties[active.id],40);
            }
            assert.equal(room.game.winner,players[0].id);
            assert.equal(room.game.penalties[players[0].id],0);
            assert.equal(room.deadlineAt,null);
            assert.equal(room.game.dropped.length,count-1);
            assertCards(room.game);
            const result=store.view(room,players[0].id);
            assert.deepEqual(result.finalHands,room.game.hands);
            assert.equal(Object.keys(result.finalHands).length,count);
            assert.throws(()=>store.action(room.code,players[1],{
                requestId:randomUUID(),version:room.version,action:{type:'nextHand'}
            }),/creator/);
            const next={requestId:randomUUID(),version:room.version,action:{type:'nextHand'}};
            room=store.action(room.code,players[0],next);
            assert.equal(room.phase,'playing');
            assert.equal(room.handNumber,2);
            assert.ok(room.deadlineAt>now);
            assert.deepEqual(store.view(room,players[0].id).finalHands,{});
            assert.equal(store.action(room.code,players[0],next).version,room.version);
            assertCards(room.game);
        } finally { store.close(); }
    });
}
