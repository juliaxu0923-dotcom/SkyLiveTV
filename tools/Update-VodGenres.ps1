$ErrorActionPreference='Stop'
$utf8=New-Object System.Text.UTF8Encoding($false)
$facts=@()
foreach($kind in @('电影','动画片')){
 $base='https://api.cntv.cn/list/getVideoAlbumList?serviceId=tvcctv&mode=2&sort=desc&fc='+[uri]::EscapeDataString($kind)+'&n=100&p='
 $first=Invoke-RestMethod ($base+'1') -TimeoutSec 25
 $all=@($first.data.list)
 for($page=2;$page -le [math]::Ceiling($first.data.total/100);$page++){$all+=@( (Invoke-RestMethod ($base+$page) -TimeoutSec 25).data.list )}
 $records=@($all | Select-Object id,title,fc,area,image,url,count,focus_date,vsetid)
 $snapshot=@{fetched_at=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds();data=@{total=$first.data.total;list=$records}} | ConvertTo-Json -Depth 8 -Compress
 $key=if($kind -eq '电影'){'movies'}else{'animation'}
 [IO.File]::WriteAllText((Join-Path $PSScriptRoot "../app/src/main/assets/vod_${key}_seed.json"),$snapshot,$utf8)
 $sample=$all | Where-Object {$_.title -notmatch '电影节|颁奖|预告|影讯|片花|首映|幕后|访谈'} | Select-Object -First 1
 $episodes=Invoke-RestMethod ('https://api.cntv.cn/NewVideo/getVideoListByAlbumIdNew?serviceId=tvcctv&mode=2&sort=asc&n=1&p=1&id='+$sample.id) -TimeoutSec 25
 $ep=$episodes.data.list | Select-Object -First 1
 $play=Invoke-RestMethod ('https://vdn.apps.cntv.cn/api/getHttpVideoInfo.do?pid='+$ep.guid) -TimeoutSec 25
 $manifestOk=$false;$segmentStatus=0
 if($ep.vip_flag -eq '0' -and $play.public -eq '1' -and $play.is_protected -eq '0' -and $play.is_preview -eq '0' -and $play.hls_url -like 'https://*'){
  try{
   $playlist=$play.hls_url
   for($level=0;$level -lt 4;$level++){
    $response=Invoke-WebRequest -UseBasicParsing $playlist -TimeoutSec 20
    $lines=if($response.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($response.Content)}else{[string]$response.Content}
    if(-not $lines.StartsWith('#EXTM3U')){throw 'Not an HLS manifest'}
    $media=($lines -split "`n" | ForEach-Object {$_.Trim()} | Where-Object {$_ -and -not $_.StartsWith('#')} | Select-Object -First 1)
    $address=[uri]::new([uri]$playlist,$media).AbsoluteUri
    if($lines -match '#EXT-X-STREAM-INF'){$playlist=$address;continue}
    $manifestOk=$true;$segmentStatus=(Invoke-WebRequest -UseBasicParsing -Method Head $address -TimeoutSec 20).StatusCode;break
   }
  }catch{Write-Warning ('Manifest check failed: '+$_.Exception.Message)}
 }
 $facts+=@{kind=$kind;total=$first.data.total;received=$records.Count;sample=$sample.title;album=$sample.id;episodes=$episodes.data.total;episode=$ep.title;guid=$ep.guid;vip_flag=$ep.vip_flag;public=$play.public;play=$play.play;protected=$play.is_protected;preview=$play.is_preview;officialPage=$ep.url;hlsPresent=([bool]$play.hls_url);manifestGet=$manifestOk;mediaHeadStatus=$segmentStatus}
}
$report=@{checked_at=[DateTimeOffset]::UtcNow.ToString('o');scope='Official metadata + HLS text GET + media HEAD only; no media payload or playback';genres=$facts} | ConvertTo-Json -Depth 8
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../docs/vod-genres-validation.json'),$report,$utf8)
$report
