const C='flanner-45';
// نصب سریع؛ نسخه‌ی جدید بلافاصله جایگزین می‌شود
self.addEventListener('install',e=>e.waitUntil(self.skipWaiting()));
// کش‌های قدیمی پاک می‌شوند و اگر این یک «به‌روزرسانی» بود، صفحه‌های باز یک‌بار تازه می‌شوند تا ظاهر قدیمی نماند
self.addEventListener('activate',e=>e.waitUntil((async()=>{const ks=await caches.keys(),old=ks.filter(k=>k!==C);await Promise.all(old.map(k=>caches.delete(k)));await clients.claim();if(old.length){(await clients.matchAll({type:'window'})).forEach(c=>{try{c.navigate(c.url)}catch(x){}})}})()));
// اول شبکه (همیشه نسخه‌ی تازه)، اگر نبود کش (کار آفلاین)
self.addEventListener('fetch',e=>{if(e.request.method!='GET')return;e.respondWith(fetch(e.request).then(r=>{if(r&&r.ok&&new URL(e.request.url).origin==location.origin){const cp=r.clone();caches.open(C).then(c=>c.put(e.request,cp))}return r}).catch(()=>caches.match(e.request).then(r=>r||caches.match('index.html'))))});
