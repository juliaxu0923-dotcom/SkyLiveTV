param([switch]$UpdateSeed)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$albumUrl='https://api.cntv.cn/list/getVideoAlbumList?serviceId=tvcctv&mode=2&sort=desc&fc=%E7%94%B5%E8%A7%86%E5%89%A7&n=100&p='
$head=Invoke-RestMethod ($albumUrl+'1') -TimeoutSec 15
$pages=[int][Math]::Ceiling($head.data.total/100.0)
$tail=if($pages -gt 1){2..$pages|ForEach-Object -Parallel {$url=$using:albumUrl;[pscustomobject]@{page=$_;data=(Invoke-RestMethod ($url+$_) -TimeoutSec 15).data}} -ThrottleLimit 4}else{@()}
$albums=@($head.data.list)+@($tail|Sort-Object page|ForEach-Object {$_.data.list})
$now=[DateTimeOffset]::UtcNow
if($UpdateSeed){$seed=@($albums|Select-Object id,title,fc,area,image,url,count,focus_date,vsetid);@{fetched_at=$now.ToUnixTimeMilliseconds();data=@{total=$head.data.total;list=$seed}}|ConvertTo-Json -Depth 10 -Compress|Set-Content (Join-Path $root 'app/src/main/assets/vod_cctv_seed.json') -Encoding utf8}
$checks=@()
foreach($album in ($albums|Select-Object -First 4)){
 $entry=[ordered]@{title=$album.title;albumId=$album.id;declared=$album.count;page=$album.url}
 try{
  $url='https://api.cntv.cn/NewVideo/getVideoListByAlbumIdNew?serviceId=tvcctv&mode=0&sort=desc&n=100&p=1&id='+$album.id
  $episodes=(Invoke-RestMethod $url -TimeoutSec 12).data
  $entry.available=$episodes.total;$latest=$episodes.list[0];$entry.latest=$latest.title;$entry.latestPublished=$latest.time;$entry.episodePage=$latest.url;$entry.nonVip=($latest.vip_flag -eq '0')
  $play=Invoke-RestMethod ('https://vdn.apps.cntv.cn/api/getHttpVideoInfo.do?pid='+$latest.guid) -TimeoutSec 12
  $allowed=$latest.vip_flag -eq '0' -and $play.ack -eq 'yes' -and $play.public -eq '1' -and $play.play -eq '1' -and $play.is_preview -eq '0' -and $play.is_invalid_copyright -eq '0' -and $play.is_protected -eq '0'
  $entry.publicPlaybackAllowed=$allowed
  if($allowed -and $play.hls_url.StartsWith('https://')){
   $hls=Invoke-WebRequest $play.hls_url -UseBasicParsing -TimeoutSec 12
   $body=if($hls.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($hls.Content)}else{[string]$hls.Content}
   if(!$body.TrimStart().StartsWith('#EXTM3U')){throw 'Not an HLS manifest'}
   $entry.manifestStatus=[int]$hls.StatusCode;$entry.mediaHost=$hls.BaseResponse.RequestMessage.RequestUri.Host
   $next=($body -split "`n"|ForEach-Object {$_.Trim()}|Where-Object {$_ -and !$_.StartsWith('#')}|Select-Object -First 1)
   $uri=[uri]::new($hls.BaseResponse.RequestMessage.RequestUri,$next)
   if($body.Contains('#EXT-X-STREAM-INF')){
    $hls=Invoke-WebRequest $uri -UseBasicParsing -TimeoutSec 12
    $body=if($hls.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($hls.Content)}else{[string]$hls.Content}
    $next=($body -split "`n"|ForEach-Object {$_.Trim()}|Where-Object {$_ -and !$_.StartsWith('#')}|Select-Object -First 1)
    $uri=[uri]::new($hls.BaseResponse.RequestMessage.RequestUri,$next)
   }
   $media=Invoke-WebRequest -Method Head $uri -UseBasicParsing -TimeoutSec 12
   $entry.mediaHead=[int]$media.StatusCode;$entry.mediaType=[string]$media.Headers['Content-Type']
  }
 }catch{$entry.error=$_.Exception.Message}
 $checks+=[pscustomobject]$entry
}
$extra=@()
try{
 $q=[uri]::EscapeDataString('filetype:video deepcat:"Videos of films in Chinese"')
 $r=Invoke-RestMethod ('https://commons.wikimedia.org/w/api.php?action=query&format=json&list=search&srnamespace=6&srlimit=3&srsearch='+$q) -TimeoutSec 15
 $extra+=[pscustomobject]@{provider='Commons Chinese';total=$r.query.searchinfo.totalhits;sample=$r.query.search.title}
 $q=[uri]::EscapeDataString('filetype:video deepcat:"Film serials"')
 $r=Invoke-RestMethod ('https://commons.wikimedia.org/w/api.php?action=query&format=json&list=search&srnamespace=6&srlimit=3&srsearch='+$q) -TimeoutSec 15
 $extra+=[pscustomobject]@{provider='Commons serials';total=$r.query.searchinfo.totalhits;sample=$r.query.search.title}
 $q=[uri]::EscapeDataString('collection:feature_films AND mediatype:movies AND licenseurl:*publicdomain* AND year:[1900 TO 1931]')
 $r=Invoke-RestMethod ('https://archive.org/advancedsearch.php?q='+$q+'&fl[]=identifier&fl[]=title&fl[]=licenseurl&rows=2&output=json') -TimeoutSec 15
 $extra+=[pscustomobject]@{provider='Archive classics';total=$r.response.numFound;sample=$r.response.docs.title}
 $m=Invoke-RestMethod 'https://archive.org/metadata/abraham_lincoln' -TimeoutSec 15
 $video=$m.files|Where-Object {$_.name -eq 'abraham_lincoln.mp4'}|Select-Object -First 1
 $h=Invoke-WebRequest -Method Head ('https://archive.org/download/abraham_lincoln/'+$video.name) -UseBasicParsing -TimeoutSec 15
 $extra+=[pscustomobject]@{provider='Archive sample';id='abraham_lincoln';license=$m.metadata.licenseurl;mediaHead=[int]$h.StatusCode;type=[string]$h.Headers['Content-Type']}
}catch{$extra+=[pscustomobject]@{error=$_.Exception.Message}}
$result=[ordered]@{checkedAt=$now.ToString('o');officialTotal=$head.data.total;received=$albums.Count;uniqueIds=@($albums.id|Sort-Object -Unique).Count;searchExample=@($albums|Where-Object {$_.title.Contains('家在澳门')}|Select-Object title,id,count);dramas=$checks;secondaryCatalogs=$extra;mediaPayloadDownloaded=$false;notes='Metadata, manifest and HTTP HEAD only; no full media decoding or television playback verification.'}
$result|ConvertTo-Json -Depth 10|Set-Content (Join-Path $root 'docs/vod-validation.json') -Encoding utf8
$result|ConvertTo-Json -Depth 8
