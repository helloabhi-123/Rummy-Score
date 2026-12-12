import { DatabaseSync, backup } from 'node:sqlite';
import { openSync, closeSync, chmodSync, linkSync, unlinkSync } from 'node:fs';
import { resolve } from 'node:path';
import { randomUUID } from 'node:crypto';
import { pathToFileURL } from 'node:url';

export function verifySnapshot(path) {
  const db=new DatabaseSync(path,{readOnly:true});
  try {
    const version=db.prepare('PRAGMA user_version').get().user_version;
    if(![2,3].includes(version))throw new Error('Expected schema 2 or 3');
    if(version===3)db.prepare('SELECT 1 FROM player_profiles LIMIT 1').get();
    if(db.prepare('PRAGMA integrity_check').get().integrity_check!=='ok')throw new Error('Database integrity check failed');
    if(db.prepare('PRAGMA foreign_key_check').all().length)throw new Error('Broken database references');
    for(const name of ['players','sessions','rooms','room_players','matches','actions','room_events','room_creations'])
      db.prepare(`SELECT 1 FROM ${name} LIMIT 1`).get();
  } finally { db.close(); }
}

// Used both for live online backups and restore into a NEW, stopped database path.
// Never replaces an existing file; SQLite's backup API includes committed WAL data.
export async function snapshot(source,destination) {
  source=resolve(source);destination=resolve(destination);
  if(source===destination)throw new Error('Choose a different destination');
  verifySnapshot(source);
  const temporary=destination+'.'+randomUUID()+'.tmp';
  closeSync(openSync(temporary,'wx',0o600));
  const db=new DatabaseSync(source,{readOnly:true});
  try {
    await backup(db,temporary);
    chmodSync(temporary,0o600);verifySnapshot(temporary);
    // Atomic publication without overwriting an existing backup or live database.
    linkSync(temporary,destination);
  } finally { db.close();unlinkSync(temporary); }
}

if(process.argv[1] && import.meta.url===pathToFileURL(resolve(process.argv[1])).href) {
  if(process.argv.length!==4)throw new Error('Usage: node server/scripts/snapshot.mjs SOURCE NEW_DESTINATION');
  await snapshot(process.argv[2],process.argv[3]);
  console.log('Verified database snapshot created. Keep it private.');
}
