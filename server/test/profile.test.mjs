import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {Store} from '../src/store.mjs';

test('schema 2 upgrades without losing seats and pictures survive a restart',()=>{
  const dir=mkdtempSync(join(tmpdir(),'rummy-profile-')),path=join(dir,'state.db');let store;
  try {
    store=new Store(path);const session=store.session('Existing player'),player=store.authenticate(session.token),room=store.create(player);
    store.db.exec('DROP TABLE player_profiles; PRAGMA user_version=2');store.close();
    store=new Store(path);
    assert.equal(store.db.prepare('PRAGMA user_version').get().user_version,3);
    const restored=store.authenticate(session.token);
    assert.equal(restored.avatar,'logo');assert.equal(store.get(room.code).players[0].id,player.id);
    store.updateProfile(restored,{name:'Renamed player',avatar:'king'});store.close();
    store=new Store(path);
    assert.equal(store.authenticate(session.token).avatar,'king');
    assert.equal(store.view(store.get(room.code),player.id).players[0].name,'Renamed player');
    assert.equal(store.view(store.get(room.code),player.id).players[0].avatar,'king');
  } finally {store?.close();rmSync(dir,{recursive:true,force:true});}
});
