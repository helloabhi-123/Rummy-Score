import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {createServer} from '../src/server.mjs';
import {deck,assertCards,penalty} from '../src/engine.mjs';

for (const count of [1,2,3,4,5,6]) {
    test(`${count} players: sequential turns, private hands and synchronized results`, async t => {
        const {server,store}=createServer({tickMs:0});
        await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
        t.after(()=>new Promise(resolve=>{server.close(resolve);server.closeAllConnections();}));
        const base=`http://127.0.0.1:${server.address().port}`;
        async function request(path,player,body,expected=200) {
            const response=await fetch(base+path,{method:body?'POST':'GET',
                headers:{'Content-Type':'application/json',...(player?{Authorization:`Bearer ${player.token}`}:{})},
                ...(body?{body:JSON.stringify(body)}:{})});
            const json=await response.json();
            assert.equal(response.status,expected,json.error);
            return json;
        }
        const players=[];
        for(let seat=0;seat<count;seat++) players.push(await request('/v1/sessions',null,{name:`Test seat ${seat+1}`},201));
        let room=await request('/v1/rooms',players[0],{},201);
        const path=`/v1/rooms/${room.code}`;
        async function action(player,move,expected=200) {
            const view=await request(path,player);
            const command={requestId:randomUUID(),version:view.version,action:move};
            const result=await request(path+'/actions',player,command,expected);
            if(expected===200) room=result;
            return command;
        }
        for(const player of players.slice(1)) {
            await request(path+'/join',player,{});
            await action(players[0],{type:'approve',playerId:player.playerId});
        }
        for(const player of players) await action(player,{type:'ready',ready:true});
        if(count===1) {
            await action(players[0],{type:'start'},400);
            assert.equal((await request(path,players[0])).phase,'lobby');
            return;
        }
        await action(players[0],{type:'start'});
        for(let turn=0;turn<count*2;turn++) {
            const player=players[(turn+1)%count];
            assert.equal(room.game.turnId,player.playerId);
            await action(players[(turn+2)%count],{type:'draw',source:'closed'},400);
            const command=await action(player,{type:'draw',source:'closed'});
            assert.equal(room.game.hand.length,14);
            if(turn<count) {
                const replay=await request(path+'/actions',player,command);
                assert.equal(replay.ackRequestId,command.requestId);
                assert.equal(replay.game.hand.length,14);
            }
            await action(player,{type:'discard',cardId:room.game.hand.at(-1)});
            const stored=store.get(room.code).game;
            assertCards(stored);
            for(const viewer of players) {
                const view=await request(path,viewer);
                assert.deepEqual(view.game.hand,stored.hands[viewer.playerId]);
                assert.equal(view.game.hand.length,13);
                assert.equal(view.game.hands,undefined);
                assert.equal(view.game.deck,undefined);
                assert.equal(view.game.turnId,players[(turn+2)%count].playerId);
                assert.ok(view.players.every(seat=>seat.hand===undefined && seat.token===undefined));
            }
        }
        // Keep the normal shuffled-turn test above separate from a reproducible closing-hand fixture.
        const snapshot=store.get(room.code),game=snapshot.game;
        const winner=players.find(player=>player.playerId===game.order[game.turn]);
        const groups=[['0:H:3','0:H:4','0:H:5'],['0:C:6','0:C:7','0:C:8'],
            ['0:H:2','0:S:2','0:D:2'],['0:H:12','0:S:12','0:D:12','0:C:12']];
        game.indicator='1:S:9';game.wildRank=9;
        const remaining=deck().filter(id=>id!==game.indicator && !groups.flat().includes(id));
        for(const player of players) game.hands[player.playerId]=player===winner?groups.flat():remaining.splice(0,13);
        game.discard=[remaining.shift()];game.deck=remaining;
        store.transaction(()=>store.save(snapshot));
        assertCards(game);
        const expectedScores=Object.fromEntries(players.map(player=>[player.playerId,
            player===winner?0:penalty(game.hands[player.playerId],9)]));
        await action(winner,{type:'draw',source:'closed'});
        await action(winner,{type:'declare',cardId:room.game.hand.at(-1),groups});
        for(const player of players) {
            const result=await request(path,player);
            assert.equal(result.phase,'finished');
            assert.equal(result.game.winnerId,winner.playerId);
            for(const seat of result.players) assert.equal(seat.penalty,expectedScores[seat.id]);
        }
        await action(winner,{type:'draw',source:'closed'},400);
        assertCards(store.get(room.code).game);
    });
}
