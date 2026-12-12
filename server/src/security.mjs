import { isIP } from 'node:net';

// Fixed windows with bounded memory. Unknown clients fail closed at capacity.
export class RateLimits {
  constructor(clock=Date.now, capacity=10000) { this.clock=clock; this.capacity=capacity; this.buckets=new Map(); }
  take(key, limit, windowMs=60000) {
    const now=this.clock();
    let bucket=this.buckets.get(key);
    if(!bucket || now>=bucket.until) {
      for(const [id,value] of this.buckets) if(now>=value.until)this.buckets.delete(id);
      if(!this.buckets.has(key) && this.buckets.size>=this.capacity)return false;
      bucket={until:now+windowMs,count:0};this.buckets.set(key,bucket);
    }
    return ++bucket.count<=limit;
  }
}

export function clientAddress(req, trustLoopbackProxy=false) {
  const peer=req.socket.remoteAddress;
  if(trustLoopbackProxy && ['127.0.0.1','::1','::ffff:127.0.0.1'].includes(peer)) {
    const forwarded=req.headers['x-rummy-client-ip'];
    if(typeof forwarded!=='string' || !isIP(forwarded))throw new Error('Missing trusted proxy address');
    return forwarded;
  }
  return peer;
}
