/* Android app helper: saving files and printing */
(function(){
if(!window.AndroidBridge)return;
var B=window.AndroidBridge;
window.__app=function(w){
 if(!w||w.__appDone)return;w.__appDone=true;
 var blobs={},make=w.URL.createObjectURL.bind(w.URL);
 w.URL.createObjectURL=function(o){var u=make(o);if(o&&o.size!==undefined)blobs[u]=o;return u};
 function isFile(a){return a&&a.hasAttribute&&a.hasAttribute('download')&&/^(blob|data):/.test(a.href)}
 function save(a){
  var href=a.href,name=a.getAttribute('download')||'report';
  var got=blobs[href]?Promise.resolve(blobs[href]):w.fetch(href).then(function(r){return r.blob()});
  got.then(function(blob){
   var rd=new w.FileReader();
   rd.onload=function(){
    var s=String(rd.result),d=s.slice(s.indexOf(',')+1),id=B.beginFile(name,blob.type||'');
    for(var i=0;i<d.length;i+=262144)B.addChunk(id,d.slice(i,i+262144));
    B.endFile(id);
   };
   rd.readAsDataURL(blob);
  }).catch(function(){w.alert('FILE SAVE FAILED')});
 }
 var P=w.HTMLAnchorElement.prototype,click=P.click,dispatch=w.EventTarget.prototype.dispatchEvent;
 P.click=function(){if(isFile(this))return save(this);return click.call(this)};
 P.dispatchEvent=function(e){if(e&&e.type==='click'&&isFile(this)){save(this);return true}return dispatch.call(this,e)};
 w.document.addEventListener('click',function(e){
  var a=e.target.closest&&e.target.closest('a[download]');
  if(isFile(a)){e.preventDefault();save(a)}
 },true);
 w.print=function(){
  w.dispatchEvent(new w.Event('beforeprint'));
  try{
   var d=w.document,root=d.documentElement.cloneNode(true);
   var from=d.documentElement.querySelectorAll('canvas,img,input,select,textarea'),
       to=root.querySelectorAll('canvas,img,input,select,textarea');
   for(var i=0;i<from.length;i++){
    var s=from[i],t=to[i],tag=s.tagName;
    try{
     if(tag==='CANVAS'){var im=d.createElement('img');im.src=s.toDataURL();im.className=t.className;im.style.cssText=s.style.cssText;im.style.width=(s.offsetWidth||s.width)+'px';im.style.maxWidth='100%';if(s.id)im.id=s.id;t.parentNode.replaceChild(im,t)}
     else if(tag==='IMG'){if(/^blob:/.test(s.src)&&s.naturalWidth){var c=d.createElement('canvas');c.width=s.naturalWidth;c.height=s.naturalHeight;c.getContext('2d').drawImage(s,0,0);t.setAttribute('src',c.toDataURL('image/jpeg',0.9))}t.removeAttribute('loading')}
     else if(tag==='INPUT'){t.setAttribute('value',s.value);if(s.checked)t.setAttribute('checked','');else t.removeAttribute('checked')}
     else if(tag==='SELECT'){for(var j=0;j<t.options.length;j++){if(j===s.selectedIndex)t.options[j].setAttribute('selected','');else t.options[j].removeAttribute('selected')}}
     else t.textContent=s.value;
    }catch(x){}
   }
   root.querySelectorAll('script,iframe').forEach(function(n){n.remove()});
   B.printPage('<!DOCTYPE html>'+root.outerHTML,d.title||'Report');
  }catch(x){w.alert('PRINT FAILED: '+x.message)}
  w.dispatchEvent(new w.Event('afterprint'));
 };
};
window.__app(window);
})();
