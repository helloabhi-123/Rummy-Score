const origin=process.argv[2]||'http://127.0.0.1:8080';
const url=new URL(origin);
if(!['https:','http:'].includes(url.protocol) || url.username || url.password)throw new Error('Invalid service origin');
try {
  const response=await fetch(new URL('/health',url),{signal:AbortSignal.timeout(5000),redirect:'error'});
  const body=await response.json();
  if(response.status!==200 || body.status!=='ok' || body.protocol!==2)throw new Error('Unhealthy service');
  console.log('RummyScore protocol 2 healthy');
}catch {console.error('RummyScore health check failed');process.exitCode=1;}
