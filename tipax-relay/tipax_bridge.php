<?php
declare(strict_types=1);
/**
 * Tipax secure relay v1 - upload as sms/api/tipax_bridge.php.
 * No SMS is sent by this server: Android sends after a local user confirmation.
 * Keep the SQLite database outside the web root.
 */
header('Content-Type: application/json; charset=utf-8');
header('Cache-Control: no-store');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');
if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    header('Access-Control-Allow-Methods: POST, OPTIONS');
    header('Access-Control-Allow-Headers: Content-Type');
    http_response_code(204);
    exit;
}
function reply(array $data, int $http=200): never {
    http_response_code($http);
    echo json_encode($data, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
    exit;
}
function fail(string $text, int $http=400): never {reply(['ok'=>false,'error'=>$text],$http);}
if ($_SERVER['REQUEST_METHOD'] !== 'POST') fail('POST required',405);
if ((int)($_SERVER['CONTENT_LENGTH'] ?? 0) > 1024*1024) fail('Request too large',413);
$raw=file_get_contents('php://input');
if ($raw===false || strlen($raw)>1024*1024) fail('Request too large',413);
$input=json_decode($raw,true);
if (!is_array($input)) fail('Invalid JSON');
$op=(string)($input['op']??'');
$path=getenv('TIPAX_BRIDGE_DB_PATH');
if (!$path) {
    $folder=dirname(__DIR__,3).'/tipax_bridge_private';
    if (!is_dir($folder) && !mkdir($folder,0700,true) && !is_dir($folder)) fail('Private storage unavailable',500);
    $path=$folder.'/bridge.sqlite';
}
try {
    $db=new PDO('sqlite:'.$path,null,null,[PDO::ATTR_ERRMODE=>PDO::ERRMODE_EXCEPTION,PDO::ATTR_DEFAULT_FETCH_MODE=>PDO::FETCH_ASSOC]);
    $db->exec('PRAGMA busy_timeout=5000; PRAGMA journal_mode=WAL');
    $db->exec('CREATE TABLE IF NOT EXISTS devices (id TEXT PRIMARY KEY, secret_hash TEXT UNIQUE NOT NULL, created_at INTEGER NOT NULL)');
    $db->exec('CREATE TABLE IF NOT EXISTS pairings (id TEXT PRIMARY KEY, device_id TEXT NOT NULL, requester_hash TEXT NOT NULL, label TEXT NOT NULL, status TEXT NOT NULL, grant_plain TEXT, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL)');
    $db->exec('CREATE TABLE IF NOT EXISTS grants (device_id TEXT NOT NULL, token_hash TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(device_id,token_hash))');
    $db->exec('CREATE TABLE IF NOT EXISTS jobs (id TEXT PRIMARY KEY, device_id TEXT NOT NULL, idempotency TEXT NOT NULL, payload TEXT NOT NULL, created_at INTEGER NOT NULL, acked INTEGER NOT NULL DEFAULT 0, report TEXT, UNIQUE(device_id,idempotency))');
    $db->prepare('DELETE FROM pairings WHERE expires_at<?')->execute([time()-3600]);
    $db->prepare('DELETE FROM jobs WHERE created_at<?')->execute([time()-30*86400]);
} catch(Throwable $e) {fail('Storage initialization failed',500);}
function textField(array $obj,string $key,int $max=200): string {
    $s=$obj[$key]??'';
    if(!is_string($s))return '';
    return trim(mb_substr($s,0,$max));
}
function randomHex(int $bytes=16): string {return bin2hex(random_bytes($bytes));}
function validDeviceId(string $id): bool {return (bool)preg_match('/^[0-9]{8}$/D',$id);}
function deviceAuth(PDO $db,array $in): string {
    $id=textField($in,'device_id',8);$secret=textField($in,'secret',64);
    if(!validDeviceId($id)||!preg_match('/^[a-f0-9]{64}$/D',$secret)) fail('Device credentials invalid',403);
    $q=$db->prepare('SELECT secret_hash FROM devices WHERE id=?');$q->execute([$id]);$row=$q->fetch();
    if(!$row || !hash_equals($row['secret_hash'],hash('sha256',$secret)))fail('Unauthorized device',403);
    return $id;
}
function grantAuth(PDO $db,array $in): string {
    $id=textField($in,'device_id',8);$grant=textField($in,'grant_token',64);
    if(!validDeviceId($id)||!preg_match('/^[a-f0-9]{64}$/D',$grant))fail('Unauthorized sender',403);
    $q=$db->prepare('SELECT 1 FROM grants WHERE device_id=? AND token_hash=?');
    $q->execute([$id,hash('sha256',$grant)]);if(!$q->fetchColumn())fail('Unauthorized sender',403);
    return $id;
}
$now=time();
try {
    if($op==='register') {
        $secret=textField($input,'secret',64);
        if(!preg_match('/^[a-f0-9]{64}$/D',$secret))fail('Invalid installation credential');
        $hash=hash('sha256',$secret);$q=$db->prepare('SELECT id FROM devices WHERE secret_hash=?');$q->execute([$hash]);$id=$q->fetchColumn();
        if(!$id) {
            $db->beginTransaction();
            for($tries=0;$tries<100;$tries++){
                $id=(string)random_int(10000000,99999999);
                try{$db->prepare('INSERT INTO devices(id,secret_hash,created_at) VALUES(?,?,?)')->execute([$id,$hash,$now]);break;}
                catch(PDOException $e){$id=null;}
            }
            if(!$id) { $db->rollBack();fail('No ID available',503); }
            $db->commit();
        }
        reply(['ok'=>true,'device_id'=>$id]);
    }
    if($op==='poll') {
        $id=deviceAuth($db,$input);
        $q=$db->prepare("SELECT id,label FROM pairings WHERE device_id=? AND status='pending' AND expires_at>? ORDER BY created_at DESC LIMIT 10");$q->execute([$id,$now]);$pairs=$q->fetchAll();
        $q=$db->prepare('SELECT id,payload FROM jobs WHERE device_id=? AND acked=0 ORDER BY created_at ASC LIMIT 20');$q->execute([$id]);$jobs=[];
        foreach($q->fetchAll() as $j){$payload=json_decode($j['payload'],true);if(is_array($payload)){$payload['id']=$j['id'];$jobs[]=$payload;}}
        reply(['ok'=>true,'pair_requests'=>$pairs,'jobs'=>$jobs]);
    }
    if($op==='pair_request') {
        $id=textField($input,'device_id',8);
        $secret=textField($input,'request_secret',64);
        $label=textField($input,'label',80);
        if(!validDeviceId($id)||!preg_match('/^[a-f0-9]{64}$/D',$secret))fail('Invalid pairing details');
        $q=$db->prepare('SELECT 1 FROM devices WHERE id=?');$q->execute([$id]);if(!$q->fetchColumn())fail('Unknown device',404);
        $q=$db->prepare("SELECT COUNT(*) FROM pairings WHERE device_id=? AND status='pending' AND expires_at>?");
        $q->execute([$id,$now]);if((int)$q->fetchColumn()>=5)fail('Too many pending requests',429);
        $pair=randomHex(16);
        $db->prepare("INSERT INTO pairings(id,device_id,requester_hash,label,status,created_at,expires_at) VALUES(?,?,?,?,?,?,?)")
          ->execute([$pair,$id,hash('sha256',$secret),$label?:'افزونه تیپاکس','pending',$now,$now+600]);
        reply(['ok'=>true,'pair_id'=>$pair,'status'=>'pending']);
    }
    if($op==='pair_status') {
        $pair=textField($input,'pair_id',32);$secret=textField($input,'request_secret',64);
        $q=$db->prepare('SELECT * FROM pairings WHERE id=? AND expires_at>?');$q->execute([$pair,$now]);$p=$q->fetch();
        if(!$p||!hash_equals($p['requester_hash'],hash('sha256',$secret)))fail('Pairing not found',404);
        if($p['status']==='approved' && is_string($p['grant_plain']) && strlen($p['grant_plain'])===64){
            $db->prepare('UPDATE pairings SET grant_plain=NULL WHERE id=?')->execute([$pair]);
            reply(['ok'=>true,'status'=>'approved','grant_token'=>$p['grant_plain'],'device_id'=>$p['device_id']]);
        }
        reply(['ok'=>true,'status'=>$p['status']]);
    }
    if($op==='approve_pair') {
        $id=deviceAuth($db,$input);$pair=textField($input,'pair_id',32);$allow=($input['allow']??false)===true;
        $q=$db->prepare("SELECT id,status FROM pairings WHERE id=? AND device_id=? AND expires_at>?");$q->execute([$pair,$id,$now]);$p=$q->fetch();
        if(!$p||$p['status']!=='pending')fail('Pairing request no longer pending',404);
        if(!$allow){$db->prepare("UPDATE pairings SET status='rejected' WHERE id=?")->execute([$pair]);reply(['ok'=>true,'status'=>'rejected']);}
        $grant=randomHex(32);$db->beginTransaction();
        $db->prepare('INSERT INTO grants(device_id,token_hash,created_at) VALUES(?,?,?)')->execute([$id,hash('sha256',$grant),$now]);
        $db->prepare("UPDATE pairings SET status='approved',grant_plain=? WHERE id=?")->execute([$grant,$pair]);$db->commit();
        reply(['ok'=>true,'status'=>'approved']);
    }
    if($op==='send_job') {
        $id=grantAuth($db,$input);
        $request=textField($input,'idempotency',100);
        if($request==='')fail('Missing idempotency key');
        $rows=$input['recipients']??null;
        if(!is_array($rows)||count($rows)>500||count($rows)===0)fail('Invalid recipients list');
        $safe=[];$seen=[];
        foreach($rows as $row){
            if(!is_array($row))continue;
            $phone=textField($row,'phone',20);$phone=preg_replace('/[\s-]+/u','',$phone);
            if(!preg_match('/^\+?[0-9]{10,15}$/D',$phone))continue;
            $track=textField($row,'tracking',60);$key=$phone.'|'.$track;
            if(isset($seen[$key]))continue;$seen[$key]=1;
            $safe[]=['name'=>textField($row,'name',120),'phone'=>$phone,'date'=>textField($row,'date',40),'tracking'=>$track];
        }
        if(!$safe)fail('No valid mobile numbers');
        $payload=['title'=>textField($input,'title',140)?:'گیرندگان تیپاکس','created_at'=>date('Y-m-d H:i',$now),'recipients'=>$safe];
        $job=randomHex(16);
        try{$db->prepare('INSERT INTO jobs(id,device_id,idempotency,payload,created_at) VALUES(?,?,?,?,?)')
          ->execute([$job,$id,$request,json_encode($payload,JSON_UNESCAPED_UNICODE|JSON_UNESCAPED_SLASHES),$now]);}
        catch(PDOException $e){$q=$db->prepare('SELECT id FROM jobs WHERE device_id=? AND idempotency=?');$q->execute([$id,$request]);$job=(string)$q->fetchColumn();if(!$job)throw $e;}
        reply(['ok'=>true,'job_id'=>$job,'accepted'=>count($safe)]);
    }
    if($op==='ack'){
        $id=deviceAuth($db,$input);$job=textField($input,'job_id',32);
        $db->prepare('UPDATE jobs SET acked=1 WHERE device_id=? AND id=?')->execute([$id,$job]);
        reply(['ok'=>true]);
    }
    if($op==='job_status'){
        $id=grantAuth($db,$input);$job=textField($input,'job_id',32);
        $q=$db->prepare('SELECT acked,report FROM jobs WHERE device_id=? AND id=?');$q->execute([$id,$job]);$row=$q->fetch();
        if(!$row)fail('Job not found',404);reply(['ok'=>true,'received'=>((int)$row['acked']===1),'report'=>json_decode((string)$row['report'],true)]);
    }
    if($op==='report') {
        $id=deviceAuth($db,$input);$job=textField($input,'job_id',32);
        $report=$input['report']??null;if(!is_array($report))fail('Invalid report');
        $db->prepare('UPDATE jobs SET report=? WHERE id=? AND device_id=?')
          ->execute([json_encode($report,JSON_UNESCAPED_UNICODE),$job,$id]);
        reply(['ok'=>true]);
    }
    fail('Unknown action',404);
} catch(Throwable $e) {
    // Intentionally no private data or exception details in public response.
    fail('Service error',500);
}
