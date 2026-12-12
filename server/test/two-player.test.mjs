import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {createServer} from '../src/server.mjs';
import {deck,assertCards,validDeclaration,penalty} from '../src/engine.mjs';

test('two-player Points room alternates turns, protects hands, confirms retries and settles a valid declaration',async t=>{
    const {server,store}=createServer({tickMs:0});
    await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
    t.after(()=>new Promise(resolve=>{server.close(resolve);server.closeAllConnections()}));
    const base='http://127.0.0.1:'+server.address().port;
    async function request(path,player,body) {
        const response=await fetch(base+path,{method:body?'POST':'GET',
            headers:{'Content-Type':'application/json',...(player?{Authorization:'Bearer '+player.token}:{})},
            ...(body?{body:JSON.stringify(body)}:{})});
        return {status:response.status,body:await response.json()};
    }
    const first=(await request('/v1/sessions',null,{name:'Player One'})).body;
    const second=(await request('/v1/sessions',null,{name:'Player Two'})).body;
    let room=(await request('/v1/rooms',first,{})).body;
    const path='/v1/rooms/'+room.code;
    room=(await request(path+'/join',second,{})).body;
    async function action(player,move,expected=200) {
        room=(await request(path,player)).body;
        const command={version:room.version,requestId:randomUUID(),action:move};
        const response=await request(path+'/actions',player,command);
        assert.equal(response.status,expected,response.body.error);
        if(expected===200)room=response.body;
        return command;
    }
    await action(first,{type:'start'},400);
    await action(first,{type:'approve',playerId:second.playerId});
    await action(first,{type:'ready',ready:true});
    await action(second,{type:'ready',ready:true});
    await action(first,{type:'start'});
    const groups=[['0:H:3','0:H:4','0:H:5'],['0:C:6','0:C:7','0:C:8'],
        ['0:H:2','0:S:2','0:D:2'],['0:H:12','0:S:12','0:D:12','0:C:12']];
    // Deterministic legal closing hand makes the declaration and score assertions reproducible.
    const fixture=store.get(room.code),game=fixture.game;
    game.indicator='1:S:9';game.wildRank=9;
    game.hands[first.playerId]=groups.flat();
    const rest=deck().filter(id=>id!==game.indicator && !groups.flat().includes(id));
    game.hands[second.playerId]=rest.splice(0,13);
    game.discard=[rest.shift()];game.deck=rest;
    store.transaction(()=>store.save(fixture));
    assertCards(game);
    for(const player of [first,second]) {
        const view=(await request(path,player)).body;
        assert.equal(view.game.hand.length,13);
        assert.equal(view.players.length,2);
        assert.equal(view.game.hands,undefined);assert.equal(view.game.deck,undefined);
        assert.equal(view.players.some(p=>p.hand!==undefined || p.token!==undefined),false);
    }
    await action(first,{type:'draw',source:'closed'},400);
    for(let cycle=0;cycle<4;cycle++) {
        for(const player of [second,first]) {
            const command=await action(player,{type:'draw',source:'closed'});
            assert.equal(room.game.hand.length,14);
            const duplicate=await request(path+'/actions',player,command);
            assert.equal(duplicate.body.ackRequestId,command.requestId);
            assert.equal(duplicate.body.game.hand.length,14);
            await action(player,{type:'draw',source:'closed'},400);
            await action(player,{type:'discard',cardId:room.game.hand.at(-1)});
            assert.equal(room.game.hand.length,13);
            const other=player===first?second:first;
            assert.equal(room.game.turnId,other.playerId);
            assert.equal((await request(path,other)).body.game.turnId,other.playerId);
            assertCards(store.get(room.code).game);
        }
    }
    await action(second,{type:'draw',source:'open'});
    const picked=room.game.hand.at(-1);
    await action(second,{type:'discard',cardId:picked},400);
    await action(second,{type:'discard',cardId:room.game.hand.find(id=>id!==picked)});
    await action(first,{type:'draw',source:'closed'});
    assert.ok(validDeclaration(groups.flat(),groups,9));
    const expectedPenalty=penalty((await request(path,second)).body.game.hand,9);
    await action(first,{type:'declare',cardId:room.game.hand.at(-1),groups});
    assert.equal(room.phase,'finished');assert.equal(room.game.winnerId,first.playerId);
    assert.equal(room.players.find(p=>p.id===first.playerId).penalty,0);
    assert.equal(room.players.find(p=>p.id===second.playerId).penalty,expectedPenalty);
    const other=(await request(path,second)).body;
    assert.equal(other.game.winnerId,first.playerId);assert.equal(other.phase,'finished');
    await action(second,{type:'draw',source:'closed'},400);
    assertCards(store.get(room.code).game);
});
