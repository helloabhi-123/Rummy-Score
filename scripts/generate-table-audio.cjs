const fs=require('fs');fs.mkdirSync('app/src/main/res/raw',{recursive:true});
const rate=22050;
for(const [name,length,tones] of [['tap',.06,[620]],['deal',.36,[260]],['draw',.13,[440]],['discard',.12,[330]],['turn',.24,[660,880]],['warning',.30,[440,440]],['win',.65,[523.25,659.25,783.99]],['ambient',12,[130.81,164.81,196]]]) {
 const n=Math.floor(rate*length),b=Buffer.alloc(44+n*2);b.write('RIFF');b.writeUInt32LE(b.length-8,4);b.write('WAVEfmt ',8);b.writeUInt32LE(16,16);b.writeUInt16LE(1,20);b.writeUInt16LE(1,22);b.writeUInt32LE(rate,24);b.writeUInt32LE(rate*2,28);b.writeUInt16LE(2,32);b.writeUInt16LE(16,34);b.write('data',36);b.writeUInt32LE(n*2,40);let seed=26;
 for(let i=0;i<n;i++){const t=i/rate;let env=Math.min(1,t/.025)*Math.min(1,(length-t)/.06),v;
  if(['draw','discard','deal'].includes(name)){seed=(seed*1664525+1013904223)>>>0;v=(seed/4294967296*2-1)*.18*(.5+.5*Math.sin(t*95))+.08*Math.sin(2*Math.PI*tones[0]*t);}
  else if(name==='ambient'){env=Math.sin(Math.PI*t/length)**2;v=tones.reduce((s,f)=>s+Math.sin(2*Math.PI*f*t),0)/tones.length*.12;}
  else {const f=tones[Math.min(tones.length-1,Math.floor(t/length*tones.length))];v=.23*Math.sin(2*Math.PI*f*t);}
  b.writeInt16LE(Math.trunc(Math.max(-1,Math.min(1,v*env))*32767),44+i*2);
 }fs.writeFileSync('app/src/main/res/raw/table_'+name+'.wav',b);
}
