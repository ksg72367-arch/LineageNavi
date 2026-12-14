(function(){
 /* 리니지 클래식 홈페이지 안에서 도는 스크립트 — 홈페이지와 같은 쿠키로 요청 (PC 네비와 같은 API)
    · 캐릭터 목록: /api/character/list?lang=ko
    · 프로필(레벨 · 경험치 %): /api/character/profile?lang=ko&characterName=..&serverId=..
    · 인벤토리: /api/character/warehouse?LANGUAGE=ko&characterName=..&serverId=..&warehouseType=0&page=N&size=30 */
 if (window.__lcApp) return;
 var BASE = 'https://lineageclassic.plaync.com', SLOW = 60000, busyE = 0, busyI = 0;
 function post(o){ try { NCB.post(JSON.stringify(o)); } catch(e){} }
 function get(path){ return fetch(BASE + path, { credentials:'include', headers:{ 'Accept':'application/json' } })
   .then(function(r){ if (r.status === 401 || r.status === 403 || (r.status === 404 && /\/api\/character\/list/.test(path))) { var e = new Error('엔씨 로그인이 필요해요'); e.login = 1; throw e; }
     if (!r.ok) throw new Error('홈페이지 응답 오류 ' + r.status); return r.json(); }); }
 var L = { cs:null, csAt:0 };
 function chars(){ if (L.cs && Date.now() - L.csAt < SLOW) return Promise.resolve(L.cs);
   return get('/api/character/list?lang=ko').then(function(d){ var out = [];
     Object.keys(d || {}).forEach(function(sid){ (d[sid] || []).forEach(function(c){ if (c && c.characterName) out.push(c); }); });
     L.cs = out; L.csAt = Date.now(); return out; }); }
 function target(want){ return chars().then(function(cs){
   if (!cs.length) throw new Error('이 엔씨 계정에 캐릭터가 없어요');
   if (want) { var m = cs.filter(function(c){ return c.characterName === want; });
     if (!m.length) throw new Error("'" + want + "' 캐릭터를 이 계정에서 못 찾았어요");
     return m.sort(function(a,b){ return (b.level||0) - (a.level||0); })[0]; }
   return cs.slice().sort(function(a,b){ return String(b.loginTime||'').localeCompare(String(a.loginTime||'')) || (b.level||0) - (a.level||0); })[0]; }); }
 var BL = { 0:'축복받은 ', 2:'저주받은 ' };
 function inventory(c){ var all = [], adena = 0;
   function page(n){ return get('/api/character/warehouse?LANGUAGE=ko&characterName=' + encodeURIComponent(c.characterName) + '&serverId=' + c.serverId + '&warehouseType=0&page=' + n + '&size=30')
     .then(function(d){ if (n === 1) adena = Number(d && d.adenaAmount) || 0; var l = (d && d.itemList) || []; all = all.concat(l);
       if (d && d.last === false && l.length && n < 60) return page(n + 1); return all; }); }
   return page(1).then(function(){ return { list: all.map(function(x){
     var nm = String(x.displayName || x.name || '').trim() || '(이름 없음)', e = Number(x.enchant) || 0, b = Number(x.bless); b = isNaN(b) ? 1 : b;
     var a = Number(x.amount) || 1; if (a > 1e9) a = 1;
     return { k:[x.nameId, e, b].join('_'), n:(BL[b] || '') + (e ? (e > 0 ? '+' : '') + e + ' ' : '') + nm, c:a, cat:x.category || '' }; }), adena: adena }; }); }
 function fail(kind, e){ post({ type:kind, ok:false, err:String(e && e.message || e), login: !!(e && e.login) }); if (e && e.login) post({ type:'login' }); }
 window.__lcApp = {
   check: function(){ get('/api/character/list?lang=ko').then(function(){ post({ type:'ready' }); }, function(e){ if (e && e.login) post({ type:'login' }); }); },
   exp: function(want){ if (busyE && Date.now() - busyE < 20000) return; busyE = Date.now();
     target(want).then(function(c){ return get('/api/character/profile?lang=ko&characterName=' + encodeURIComponent(c.characterName) + '&serverId=' + c.serverId)
       .then(function(p){ p = p || {}; var pct = parseFloat(p.expPercent);
         post({ type:'exp', ok:isFinite(pct), err:isFinite(pct) ? '' : '경험치 %를 못 받음', char:c.characterName, server:c.serverName || '',
                cls:c.pcidName || '', level:Number(p.level || c.level) || 0, pct:pct, exp:Number(p.exp || c.exp) || 0, at:Date.now() }); }); })
       .catch(function(e){ fail('exp', e); }).then(function(){ busyE = 0; }); },
   inv: function(want){ if (busyI && Date.now() - busyI < 60000) return; busyI = Date.now();
     target(want).then(function(c){ return inventory(c).then(function(r){
         post({ type:'inv', ok:true, char:c.characterName, items:r.list, adena:r.adena, at:Date.now() }); }); })
       .catch(function(e){ fail('inv', e); }).then(function(){ busyI = 0; }); }
 };
 window.__lcApp.check();
})();
