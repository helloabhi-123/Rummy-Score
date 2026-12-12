import { CLASSIC, dealClassic, classicMove } from './classic.mjs';
import { DatabaseSync } from 'node:sqlite';
import { randomBytes, randomInt, createHash, randomUUID } from 'node:crypto';
import { RULES, RuleError, requireRule, startRound, applyMove, timeoutTurn } from './engine.mjs';

const digest = token => createHash('sha256').update(token).digest('hex');
const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const roomCode = () => Array.from({length:6},() => alphabet[randomInt(alphabet.length)]).join('');
export const TURN_MS=60000, RESTART_GRACE_MS=90000;
const fault=(message,status,code)=>Object.assign(new RuleError(message),{status,code});
function canonical(value,depth=0) {
  requireRule(depth<16,'Command nesting is too deep');
  if(Array.isArray(value))return '['+value.map(v=>canonical(v,depth+1)).join(',')+']';
  if(value && typeof value==='object')return '{'+Object.keys(value).sort().map(k=>JSON.stringify(k)+':'+canonical(value[k],depth+1)).join(',')+'}';
  return JSON.stringify(value);
}
export const commandHash=body=>digest(canonical({version:body.version,action:body.action}));
export class Store {
  constructor(path,{clock=Date.now,turnMs=TURN_MS,restartGraceMs=RESTART_GRACE_MS}={}) {
    requireRule(Number.isSafeInteger(turnMs) && turnMs>0 && Number.isSafeInteger(restartGraceMs) && restartGraceMs>0,'Invalid timing policy');
    this.now=clock;this.turnMs=turnMs;this.restartGraceMs=restartGraceMs;
    this.db = new DatabaseSync(path);
    const version=this.db.prepare('PRAGMA user_version').get().user_version;
    if(version>3){this.db.close();throw new Error('Database schema is newer than this server');}
    this.db.exec(`PRAGMA foreign_keys=ON; PRAGMA journal_mode=WAL; PRAGMA busy_timeout=5000;
      CREATE TABLE IF NOT EXISTS players(id TEXT PRIMARY KEY, name TEXT NOT NULL, created_at INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS sessions(token_hash TEXT PRIMARY KEY, player_id TEXT NOT NULL REFERENCES players(id), expires_at INTEGER NOT NULL);
      CREATE TABLE IF NOT EXISTS rooms(code TEXT PRIMARY KEY, host_id TEXT NOT NULL REFERENCES players(id), version INTEGER NOT NULL, phase TEXT NOT NULL, updated_at INTEGER NOT NULL, state_json TEXT NOT NULL, turn_deadline INTEGER);
      CREATE TABLE IF NOT EXISTS room_players(room_code TEXT NOT NULL REFERENCES rooms(code), player_id TEXT NOT NULL REFERENCES players(id), seat INTEGER NOT NULL, approved INTEGER NOT NULL, ready INTEGER NOT NULL, PRIMARY KEY(room_code, player_id), UNIQUE(room_code, seat));
      CREATE TABLE IF NOT EXISTS matches(room_code TEXT PRIMARY KEY REFERENCES rooms(code), rules TEXT NOT NULL, status TEXT NOT NULL, winner_id TEXT, result_json TEXT);
      CREATE TABLE IF NOT EXISTS actions(room_code TEXT NOT NULL REFERENCES rooms(code), player_id TEXT NOT NULL REFERENCES players(id), request_id TEXT NOT NULL, version INTEGER NOT NULL, type TEXT NOT NULL, created_at INTEGER NOT NULL, request_hash TEXT, PRIMARY KEY(room_code,player_id,request_id));`);
    this.transaction(()=>{
      if(!this.db.prepare('PRAGMA table_info(rooms)').all().some(c=>c.name==='turn_deadline'))this.db.exec('ALTER TABLE rooms ADD COLUMN turn_deadline INTEGER');
      if(!this.db.prepare('PRAGMA table_info(actions)').all().some(c=>c.name==='request_hash'))this.db.exec('ALTER TABLE actions ADD COLUMN request_hash TEXT');
      this.db.exec(`CREATE TABLE IF NOT EXISTS room_events(room_code TEXT NOT NULL REFERENCES rooms(code), version INTEGER NOT NULL, kind TEXT NOT NULL, player_id TEXT, created_at INTEGER NOT NULL, PRIMARY KEY(room_code,version));
        CREATE TABLE IF NOT EXISTS room_creations(player_id TEXT NOT NULL REFERENCES players(id), request_id TEXT NOT NULL, room_code TEXT NOT NULL REFERENCES rooms(code), PRIMARY KEY(player_id,request_id));
        CREATE TABLE IF NOT EXISTS player_profiles(player_id TEXT PRIMARY KEY REFERENCES players(id) ON DELETE CASCADE, avatar TEXT NOT NULL);
        CREATE INDEX IF NOT EXISTS due_turns ON rooms(phase,turn_deadline); PRAGMA user_version=3;`);
    });
    this.recover();
  }
  close() { this.db.close(); }
  prune() {
    // Keep receipts with rooms so an interrupted command cannot be applied twice.
    // Inactive snapshots expire after 24h; physical deletion happens after 30 days.
    this.transaction(()=>{
      const cutoff=this.now()-30*86400000;
      for(const table of ['room_events','room_creations','actions','matches','room_players']) {
        this.db.prepare(`DELETE FROM ${table} WHERE room_code IN (SELECT code FROM rooms WHERE updated_at<?)`).run(cutoff);
      }
      this.db.prepare('DELETE FROM rooms WHERE updated_at<?').run(cutoff);
      this.db.prepare('DELETE FROM sessions WHERE expires_at<=?').run(this.now());
      this.db.prepare(`DELETE FROM players WHERE created_at<? AND id NOT IN (SELECT player_id FROM sessions)
        AND id NOT IN (SELECT host_id FROM rooms) AND id NOT IN (SELECT player_id FROM room_players)
        AND id NOT IN (SELECT player_id FROM actions) AND id NOT IN (SELECT player_id FROM room_creations)`).run(cutoff);
    });
  }
  transaction(work) { this.db.exec('BEGIN IMMEDIATE'); try { const result = work(); this.db.exec('COMMIT'); return result; } catch(e) { this.db.exec('ROLLBACK'); throw e; } }
  session(name) {
    requireRule(typeof name === 'string' && name.trim().length >= 1 && name.trim().length <= 24 && !/[\u0000-\u001f\u007f]/.test(name),'Use a player name of 1–24 characters');
    return this.transaction(() => {
      const id = randomUUID(), token = randomBytes(32).toString('base64url'), now = this.now();
      this.db.prepare('INSERT INTO players VALUES(?,?,?)').run(id,name.trim(),now);
      this.db.prepare('INSERT INTO sessions VALUES(?,?,?)').run(digest(token),id,now + 7*86400000);
      return { playerId:id, name:name.trim(), token, expiresAt:now + 7*86400000 };
    });
  }
  authenticate(token) {
    requireRule(typeof token === 'string' && /^[A-Za-z0-9_-]{43}$/.test(token),'Session expired. Create a new player session.');
    const player = this.db.prepare('SELECT p.id,p.name FROM sessions s JOIN players p ON p.id=s.player_id WHERE token_hash=? AND expires_at>?').get(digest(token),this.now());
    requireRule(player,'Session expired. Create a new player session.');
    player.avatar=this.db.prepare('SELECT avatar FROM player_profiles WHERE player_id=?').get(player.id)?.avatar??'logo';
    return player;
  }
  updateProfile(player,body) {
    requireRule(typeof body.name==='string' && body.name.trim().length>=1 && body.name.trim().length<=24 && !/[\u0000-\u001f\u007f]/.test(body.name),'Use a player name of 1–24 characters');
    requireRule(['logo','king','queen','initials'].includes(body.avatar),'Choose a supported player picture');
    return this.transaction(()=>{
      const name=body.name.trim(),avatar=body.avatar,changed=[];
      this.db.prepare('UPDATE players SET name=? WHERE id=?').run(name,player.id);
      this.db.prepare('INSERT INTO player_profiles VALUES(?,?) ON CONFLICT(player_id) DO UPDATE SET avatar=excluded.avatar').run(player.id,avatar);
      for(const row of this.db.prepare("SELECT r.state_json FROM rooms r JOIN room_players rp ON rp.room_code=r.code WHERE rp.player_id=? AND r.phase!='closed' AND r.updated_at>?").all(player.id,this.now()-86400000)) {
        const room=JSON.parse(row.state_json),member=room.players.find(p=>p.id===player.id);
        if(member.name===name && (member.avatar??'logo')===avatar)continue;
        member.name=name;member.avatar=avatar;room.version++;this.save(room);changed.push(room.code);
      }
      return {name,avatar,changed};
    });
  }
  get(code,{allowInactive=false}={}) {
    requireRule(typeof code === 'string' && /^[A-Z2-9]{6}$/.test(code),'Enter a six-character room code');
    const row = this.db.prepare('SELECT state_json FROM rooms WHERE code=?').get(code);
    requireRule(row,'Room not found'); const room = JSON.parse(row.state_json);
    room.policy??={turnMs:this.turnMs,restartGraceMs:this.restartGraceMs};
    if(!allowInactive && room.phase==='closed') throw fault('The room was closed by its creator',410,'ROOM_GONE');
    if(!allowInactive && this.now()-room.updatedAt>=24*3600000) throw fault('Room expired',410,'ROOM_GONE');
    return room;
  }
  save(room, create=false) {
    room.updatedAt = this.now();
    if(create) this.db.prepare('INSERT INTO rooms(code,host_id,version,phase,updated_at,state_json,turn_deadline) VALUES(?,?,?,?,?,?,?)').run(room.code,room.hostId,room.version,room.phase,room.updatedAt,JSON.stringify(room),room.deadlineAt??null);
    else this.db.prepare('UPDATE rooms SET version=?,phase=?,updated_at=?,state_json=?,turn_deadline=? WHERE code=?').run(room.version,room.phase,room.updatedAt,JSON.stringify(room),room.deadlineAt??null,room.code);
    this.db.prepare('DELETE FROM room_players WHERE room_code=?').run(room.code);
    room.players.forEach((p,seat) => this.db.prepare('INSERT INTO room_players VALUES(?,?,?,?,?)').run(room.code,p.id,seat,Number(p.approved),Number(p.ready)));
    if(room.game) this.db.prepare('INSERT INTO matches VALUES(?,?,?,?,?) ON CONFLICT(room_code) DO UPDATE SET status=excluded.status,winner_id=excluded.winner_id,result_json=excluded.result_json').run(room.code,room.rules,room.phase,room.game.winner,room.game.winner ? JSON.stringify(room.game.penalties) : null);
  }
  create(player,requestId=null,rules=RULES) {
    return this.transaction(() => {
      if(requestId!==null){
        requireRule(typeof requestId==='string' && /^[a-zA-Z0-9-]{16,80}$/.test(requestId),'Invalid request identity');
        const receipt=this.db.prepare('SELECT room_code FROM room_creations WHERE player_id=? AND request_id=?').get(player.id,requestId);
        if(receipt)return this.get(receipt.room_code,{allowInactive:true});
      }
      requireRule(this.db.prepare('SELECT COUNT(*) n FROM rooms WHERE updated_at>?').get(this.now()-86400000).n < 1000,'Server room limit reached');
      requireRule(this.db.prepare('SELECT COUNT(*) n FROM rooms WHERE host_id=? AND updated_at>? AND phase NOT IN (?,?)').get(player.id,this.now()-86400000,'finished','closed').n < 3,'You already have three active rooms. Close an unused lobby first.');
      let code; do {code=roomCode();} while(this.db.prepare('SELECT 1 FROM rooms WHERE code=?').get(code));
      requireRule([CLASSIC,RULES].includes(rules),'Unknown variant');
      const room = {code,hostId:player.id,version:1,phase:'lobby',rules,players:[{...player,approved:true,ready:false}],game:null,policy:{turnMs:this.turnMs,restartGraceMs:this.restartGraceMs},deadlineAt:null,lastEvent:null};
      this.save(room,true);
      if(requestId!==null)this.db.prepare('INSERT INTO room_creations VALUES(?,?,?)').run(player.id,requestId,code);
      return room;
    });
  }
  join(code,player) {
    return this.transaction(() => {
      const room = this.get(code);
      if(room.players.some(p => p.id === player.id)) return room;
      requireRule(room.phase === 'lobby','This game has already started');
      requireRule(room.players.length < (room.playerLimit??6),'Room is full');
      room.players.push({...player,approved:false,ready:false}); room.version++; this.save(room); return room;
    });
  }
  action(code,player,body) {
    this.expireTurns(code);
    return this.transaction(() => {
      requireRule(typeof body.requestId === 'string' && /^[a-zA-Z0-9-]{16,80}$/.test(body.requestId),'Invalid request identity');
      const hash=commandHash(body),receipt=this.db.prepare('SELECT request_hash FROM actions WHERE room_code=? AND player_id=? AND request_id=?').get(code,player.id,body.requestId);
      if(receipt){
        if(receipt.request_hash===null)throw fault('This legacy move was already recorded. Refresh the room.',409,'LEGACY_RECEIPT');
        if(receipt.request_hash!==hash)throw fault('A request ID cannot be reused for a different move.',409,'REQUEST_ID_REUSED');
        return this.get(code,{allowInactive:true});
      }
      const room=this.get(code),member=room.players.find(p=>p.id===player.id);
      if(!member)throw fault('You no longer have a seat in this room',403,'NOT_MEMBER');
      if(body.version!==room.version)throw fault('Room changed. Your move was not applied. Refresh and try again.',409,'STALE_VERSION');
      const move = body.action; requireRule(move && typeof move.type === 'string','Invalid action');
      if(['approve','remove','ready','start','leave','close','configure'].includes(move.type)) {
        requireRule(room.phase === 'lobby','Lobby is locked during a match');
        if(move.type === 'configure') {
          requireRule(player.id===room.hostId,'Only the creator can configure the lobby');
          requireRule(Number.isInteger(move.playerLimit) && move.playerLimit>=Math.max(2,room.players.length) && move.playerLimit<=6,'Choose a player limit from the current seat count to six');
          room.playerLimit=move.playerLimit;
        } else if(move.type === 'approve' || move.type === 'remove') {
          requireRule(room.hostId === player.id,'Only the room creator can manage seats');
          const target = room.players.find(p => p.id === move.playerId);
          requireRule(target && target.id !== room.hostId,'Choose a guest');
          if(move.type === 'approve') target.approved = true;
          else room.players = room.players.filter(p => p.id !== target.id);
        } else if(move.type === 'ready') { requireRule(member.approved,'Wait for host approval'); requireRule(typeof move.ready === 'boolean','Invalid ready status'); member.ready=move.ready; }
        else if(move.type === 'leave') {requireRule(player.id !== room.hostId,'The room creator can close the lobby instead');room.players=room.players.filter(p=>p.id !== player.id);}
        else if(move.type === 'close') {requireRule(player.id===room.hostId,'Only the room creator can close it');room.phase='closed';}
        else {
          requireRule(room.hostId === player.id,'Only the room creator can start');
          requireRule(room.players.length >= 2 && room.players.every(p => p.approved && p.ready),'All 2–6 players must be approved and ready');
          room.game=(room.rules===CLASSIC?dealClassic:startRound)(room.players.map(p=>p.id));room.handNumber=1;room.phase='playing';room.deadlineAt=room.rules===CLASSIC?null:this.now()+room.policy.turnMs;
        }
       } else if(move.type==='nextHand') {
        requireRule(room.phase==='finished' && player.id===room.hostId,'Only the creator can deal after a hand ends');
        const old=room.game;
        room.game=room.rules===CLASSIC
          ? dealClassic(old.order,old.order.length===2?old.order.indexOf(old.winner):(old.dealer+1)%old.order.length,old.totals)
          : startRound(old.order);
        room.handNumber=(room.handNumber??1)+1;
        room.lastEvent=null;
        room.phase='playing';
        room.deadlineAt=room.rules===CLASSIC?null:this.now()+room.policy.turnMs;
      } else {
        requireRule(room.phase === 'playing' && member.approved,'No active game for this player');
        const previous=room.game.order[room.game.turn];
        if(room.rules===CLASSIC)classicMove(room.game,player.id,move);else applyMove(room.game,player.id,move);
        if(room.game.winner){room.phase='finished';room.deadlineAt=null;}
        else if(room.rules!==CLASSIC && previous!==room.game.order[room.game.turn])room.deadlineAt=this.now()+room.policy.turnMs;
      }
      room.version++; this.save(room);
      this.db.prepare('INSERT INTO actions(room_code,player_id,request_id,version,type,created_at,request_hash) VALUES(?,?,?,?,?,?,?)').run(code,player.id,body.requestId,room.version,move.type,this.now(),hash);
      return room;
    });
  }
  event(room,kind,playerId=null) {
    room.lastEvent={kind,playerId,at:this.now()};room.version++;this.save(room);
    this.db.prepare('INSERT INTO room_events VALUES(?,?,?,?,?)').run(room.code,room.version,kind,playerId,this.now());
  }
  recover() {
    this.transaction(()=>{
      for(const row of this.db.prepare("SELECT state_json FROM rooms WHERE phase='playing' AND updated_at>?").all(this.now()-86400000)){
        const room=JSON.parse(row.state_json);
        room.policy??={turnMs:this.turnMs,restartGraceMs:this.restartGraceMs};
        if(room.rules===CLASSIC)continue;
        room.deadlineAt=Math.max(room.deadlineAt||0,this.now()+room.policy.restartGraceMs);
        this.event(room,'server_resumed');
      }
    });
  }
  expireTurns(code=null) {
    const changed=[];
    this.transaction(()=>{
      const rows=code ? this.db.prepare("SELECT state_json FROM rooms WHERE code=? AND phase='playing' AND turn_deadline<=? AND updated_at>?").all(code,this.now(),this.now()-86400000)
        : this.db.prepare("SELECT state_json FROM rooms WHERE phase='playing' AND turn_deadline<=? AND updated_at>?").all(this.now(),this.now()-86400000);
      for(const row of rows){
        const room=JSON.parse(row.state_json),playerId=timeoutTurn(room.game);
        room.phase=room.game.winner?'finished':'playing';room.deadlineAt=room.game.winner?null:this.now()+room.policy.turnMs;
        this.event(room,'turn_timed_out',playerId);changed.push(room.code);
      }
    });return changed;
  }
  view(room,playerId,seen=new Map()) {
    const member=room.players.find(p=>p.id===playerId);if(!member)throw fault('You no longer have a seat in this room',403,'NOT_MEMBER');
    const g=room.game;
    // This allowlist is the only game-state serialization boundary.
    return {protocol:2,code:room.code,version:room.version,phase:room.phase,rules:room.rules,hostId:room.hostId,selfId:playerId,serverNow:this.now(),deadlineAt:room.deadlineAt??null,policy:room.policy??{turnMs:this.turnMs,restartGraceMs:this.restartGraceMs},lastEvent:room.lastEvent??null,
      handNumber:room.handNumber??1,
      playerLimit:room.playerLimit??6,
      finalHands:room.phase==='finished' && member.approved ? g.hands : {},
      players:room.players.map(p=>({id:p.id,name:p.name,avatar:p.avatar??'logo',approved:p.approved,ready:p.ready,online:this.now()-(seen.get(p.id)||0)<45000,cardCount:g?.hands[p.id]?.length||0,dropped:g?.dropped.includes(p.id)||false,penalty:g?.penalties[p.id]??null})),
      game:g && member.approved ? {...(room.rules===CLASSIC?{melds:g.melds,totals:g.totals,double:g.double??false,picked:g.order[g.turn]===playerId?g.picked:null}:{}),hand:g.hands[playerId],indicator:g.indicator,wildRank:g.wildRank,discardTop:g.discard.at(-1)??null,closedCount:g.deck.length,turnId:g.order[g.turn],stage:g.stage,winnerId:g.winner,penalties:g.penalties} : null};
  }
}
