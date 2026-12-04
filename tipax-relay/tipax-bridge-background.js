/* Include in existing Tipax MV3 service worker via importScripts(). */
const TIPAX_BRIDGE_URL = 'https://adresyar.ir/sms/api/tipax_bridge.php';
async function relay(data) {
  const result=await fetch(TIPAX_BRIDGE_URL,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});
  const json=await result.json();if(!result.ok||!json.ok)throw Error(json.error||'خطای سرور');return json;
}
function secretHex(){const a=crypto.getRandomValues(new Uint8Array(32));return Array.from(a,b=>b.toString(16).padStart(2,'0')).join('');}
chrome.runtime.onMessage.addListener((msg,sender,respond)=>{
  if(!msg||msg.type!=='TIPAX_ANDROID')return;
  (async()=>{
    const id=String(msg.deviceId||'').trim();
    if(!/^\d{8}$/.test(id))throw Error('شناسه دستگاه باید ۸ رقمی باشد');
    const data=await chrome.storage.local.get(['tipaxApprovedPhones','tipaxPendingPhones']);
    const phones=data.tipaxApprovedPhones||{},pending=data.tipaxPendingPhones||{};
    if(msg.cmd==='pair'){
      const request_secret=secretHex();
      const result=await relay({op:'pair_request',device_id:id,request_secret,label:'افزونه تیپاکس'});
      pending[id]={pair_id:result.pair_id,request_secret};
      await chrome.storage.local.set({tipaxPendingPhones:pending});
      return {status:'pending'};
    }
    if(msg.cmd==='pair_status'){
      if(!pending[id])throw Error('اتصال در انتظار پیدا نشد');
      const result=await relay({op:'pair_status',pair_id:pending[id].pair_id,request_secret:pending[id].request_secret});
      if(result.grant_token){phones[id]={token:result.grant_token};delete pending[id];
        await chrome.storage.local.set({tipaxApprovedPhones:phones,tipaxPendingPhones:pending});}
      return {status:result.status};
    }
    if(msg.cmd==='send'){
      if(!phones[id])return {status:'unpaired'};
      const rows=(msg.rows||[]).map(r=>({
        name:String(r.name||''),phone:String(r.phone||''),date:String(r.date||''),
        tracking:String(r.tracking||r.barcode||'')
      }));
      const result=await relay({op:'send_job',device_id:id,grant_token:phones[id].token,
        idempotency:crypto.randomUUID(),title:msg.title||'گیرندگان تیپاکس',recipients:rows});
      return {status:'accepted',jobId:result.job_id,count:result.accepted};
    }
    throw Error('درخواست ناشناخته');
  })().then(respond,e=>respond({error:e.message||String(e)}));
  return true;
});
