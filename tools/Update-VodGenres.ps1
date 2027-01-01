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
 $facts+=@{kind=$kind;total=$first.data.total;received=$records.Count;sample=$sample.title;album=$sample.id;episodes=$episodes.data.total;episode=$ep.title;guid=$ep.guid;vip_flag=$ep.vip_flag;public=$play.public;play=$play.play;protected=$play.is_protected;preview=$play.is_preview;officialPage=$ep.url;hlsPresent=([bool]$play.hls_url)}
}
$report=@{checked_at=[DateTimeOffset]::UtcNow.ToString('o');scope='Official metadata only; no media playback or audio downloaded';genres=$facts} | ConvertTo-Json -Depth 8
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../docs/vod-genres-validation.json'),$report,$utf8)
$report
