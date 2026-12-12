import test from 'node:test';
import assert from 'node:assert/strict';
import {randomUUID} from 'node:crypto';
import {Store} from '../src/store.mjs';

test('host seat limit is authoritative and configuration is restricted to the lobby',()=>{
    const store=new Store(':memory:');
    try {
        const players=Array.from({length:3},(_,index)=>store.authenticate(store.session(`Settings ${index}`).token));
        let room=store.create(players[0]);
        const action=(player,move)=>store.action(room.code,player,{requestId:randomUUID(),version:room.version,action:move});
        room=action(players[0],{type:'configure',playerLimit:2});
        assert.equal(store.view(room,players[0].id).playerLimit,2);
        room=store.join(room.code,players[1]);
        assert.throws(()=>store.join(room.code,players[2]),/full/);
        assert.throws(()=>action(players[1],{type:'configure',playerLimit:6}),/creator/);
        assert.throws(()=>action(players[0],{type:'configure',playerLimit:1}),/limit/);
        room=action(players[0],{type:'configure',playerLimit:3});
        room=store.join(room.code,players[2]);
        assert.equal(room.players.length,3);
    } finally {store.close();}
});
