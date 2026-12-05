package com.zinou.voice

/** صفحة الهاتف لإرسال مفتاح Gemini إلى السيارة */
object WebPage {
    fun html(token: String): String = PAGE.replace("__TOKEN__", token)

    private const val PAGE = """<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0A0D1A">
<title>Zinou Voice — ربط المفتاح</title>
<style>
*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}
body{margin:0;min-height:100vh;background:#0A0D1A;color:#EEF1FA;font-family:-apple-system,"Segoe UI",Roboto,"Noto Sans Arabic",Tahoma,sans-serif}
.hero{background:linear-gradient(135deg,#7B3FF2 0%,#4B4FE8 55%,#1F8FE8 100%);padding:34px 22px 64px;border-radius:0 0 32px 32px;position:relative;overflow:hidden}
.hero:after{content:"";position:absolute;width:240px;height:240px;border-radius:50%;background:rgba(255,255,255,.08);top:-100px;left:-80px}
.brand{display:flex;align-items:center;gap:14px;position:relative;z-index:1}
.logo{width:56px;height:56px;border-radius:18px;background:rgba(255,255,255,.18);display:flex;align-items:center;justify-content:center}
.brand h1{margin:0;font-size:24px;font-weight:800;letter-spacing:.3px}
.brand p{margin:2px 0 0;opacity:.85;font-size:14px}
main{max-width:480px;margin:-40px auto 30px;padding:0 16px;position:relative;z-index:2}
.card{background:#141A2E;border:1px solid #232C4A;border-radius:22px;padding:20px;margin-bottom:14px;box-shadow:0 10px 30px rgba(0,0,0,.35)}
.step{display:flex;gap:14px;align-items:flex-start}
.num{flex:none;width:34px;height:34px;border-radius:50%;background:linear-gradient(135deg,#7B3FF2,#1F8FE8);display:flex;align-items:center;justify-content:center;font-weight:800}
.step h2{margin:4px 0 4px;font-size:17px}
.fr{color:#8D96B5;font-size:13px;direction:ltr;text-align:right;margin:0}
.btn{display:flex;align-items:center;justify-content:center;gap:8px;width:100%;margin-top:14px;padding:15px;border:0;border-radius:16px;
  font:inherit;font-size:16px;font-weight:700;color:#fff;background:linear-gradient(135deg,#7B3FF2,#1F8FE8);text-decoration:none;cursor:pointer}
.btn.ghost{background:#1C2440;color:#B9C6FF;border:1px solid #2F3A63}
.btn:disabled{opacity:.6}
input{width:100%;margin-top:14px;padding:15px 16px;font-size:16px;border-radius:16px;border:1.5px solid #2F3A63;background:#0F1426;color:#fff;
  direction:ltr;text-align:left;outline:none;font-family:ui-monospace,Menlo,monospace}
input:focus{border-color:#7B5CFF}
.msg{margin-top:12px;font-size:14px;min-height:20px}
.err{color:#FF7A85}
.done{text-align:center;padding:34px 20px}
.check{width:84px;height:84px;margin:0 auto 16px;border-radius:50%;background:rgba(61,220,151,.12);display:flex;align-items:center;justify-content:center;animation:pop .4s ease}
@keyframes pop{from{transform:scale(.6);opacity:0}to{transform:scale(1);opacity:1}}
.spin{width:18px;height:18px;border:2.5px solid rgba(255,255,255,.4);border-top-color:#fff;border-radius:50%;animation:r .8s linear infinite}
@keyframes r{to{transform:rotate(360deg)}}
.foot{text-align:center;color:#5E6788;font-size:12px;margin-top:18px}
.hide{display:none}
</style>
</head>
<body>
<div class="hero">
  <div class="brand">
    <div class="logo">
      <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="2.2" stroke-linecap="round"><rect x="9" y="3" width="6" height="11" rx="3" fill="#fff"/><path d="M5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21M8.5 21h7"/></svg>
    </div>
    <div>
      <h1>Zinou Voice</h1>
      <p>ربط مفتاح Gemini بالسيارة · Lier la clé</p>
    </div>
  </div>
</div>

<main id="form">
  <div class="card">
    <div class="step">
      <div class="num">1</div>
      <div>
        <h2>أنشئ مفتاحاً مجانياً</h2>
        <p class="fr">Créez une clé gratuite (compte Google)</p>
      </div>
    </div>
    <a class="btn ghost" href="https://aistudio.google.com/apikey" target="_blank" rel="noopener">فتح Google AI Studio ↗</a>
    <p class="fr" style="margin-top:10px">اضغط «Create API key» ثم انسخ المفتاح · Touchez « Create API key » puis copiez la clé</p>
  </div>

  <div class="card">
    <div class="step">
      <div class="num">2</div>
      <div>
        <h2>الصق المفتاح وأرسله</h2>
        <p class="fr">Collez la clé et envoyez-la à la voiture</p>
      </div>
    </div>
    <input id="key" placeholder="AIza…" autocomplete="off" autocapitalize="off" spellcheck="false">
    <button class="btn" id="send"><span id="sendTxt">إرسال إلى السيارة · Envoyer</span></button>
    <div class="msg" id="msg"></div>
  </div>
  <div class="foot">المفتاح شخصي، لا تشاركه · La clé est personnelle</div>
</main>

<main id="ok" class="hide">
  <div class="card done">
    <div class="check">
      <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="#3DDC97" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12.5l4.5 4.5L19 7.5"/></svg>
    </div>
    <h2 style="margin:0 0 6px">تم الربط بنجاح</h2>
    <p class="fr" style="text-align:center">Clé reçue par la voiture ✓</p>
    <p style="color:#8D96B5;margin-top:16px">قل «Zinou» في السيارة وابدأ الحديث 🎙</p>
  </div>
</main>

<script>
var T = "__TOKEN__";
var keyEl = document.getElementById("key"), btn = document.getElementById("send"),
    txt = document.getElementById("sendTxt"), msg = document.getElementById("msg");
function show(m){ msg.className = "msg err"; msg.textContent = m; }
btn.onclick = function(){
  var k = keyEl.value.replace(/\s+/g, "");
  if (!/^[A-Za-z0-9_\-]{30,}$/.test(k)) { show("المفتاح غير صحيح، يجب أن يبدأ بـ AIza · Clé invalide"); return; }
  btn.disabled = true; txt.innerHTML = '<span class="spin"></span>';
  var x = new XMLHttpRequest();
  x.open("POST", "/save", true);
  x.setRequestHeader("Content-Type", "application/x-www-form-urlencoded");
  x.onload = function(){
    btn.disabled = false; txt.textContent = "إرسال إلى السيارة · Envoyer";
    var r = {}; try { r = JSON.parse(x.responseText); } catch(e) {}
    if (r.ok) { document.getElementById("form").className = "hide"; document.getElementById("ok").className = ""; }
    else if (r.error === "token") show("الرابط قديم: امسح رمز QR من جديد على شاشة السيارة · Rescannez le QR");
    else show("المفتاح غير صحيح · Clé invalide");
  };
  x.onerror = function(){ btn.disabled = false; txt.textContent = "إرسال إلى السيارة · Envoyer";
    show("تعذر الوصول إلى السيارة، تأكد أن الهاتف على نفس Wi-Fi · Même Wi-Fi ?"); };
  x.send("t=" + encodeURIComponent(T) + "&key=" + encodeURIComponent(k));
};
</script>
</body>
</html>"""
}
