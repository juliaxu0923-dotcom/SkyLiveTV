$ErrorActionPreference='Stop'
$ua='NiuBTV/2.0 (https://github.com/juliaxu0923-dotcom/SkyLiveTV; public video catalog)'
$samples=@(@{title='乐土之狱';id='123352-1-1'},@{title='仙逆 第172集 线路一';id='210-1-172'},@{title='仙逆 第1集 线路二';id='210-2-1'})
$facts=@()
Add-Type -AssemblyName System.Net.Http
foreach($sample in $samples){
 $fact=@{title=$sample.title;episode=$sample.id;success=$false;manifestLayers=0;mediaGetStatus=0;headerBytesRead=0}
 try{
  $html=(Invoke-WebRequest -UseBasicParsing ('https://m.hdhjgc.cn/vodplay/'+$sample.id+'.html') -UserAgent $ua -TimeoutSec 15).Content
  $match=[regex]::Match($html,'var\s+player_[a-zA-Z0-9_]+\s*=\s*(\{[^<]*?\})\s*</script>');if(-not $match.Success){throw 'No public config'}
  $p=$match.Groups[1].Value|ConvertFrom-Json
  if($p.encrypt -ne 0 -or $p.points -ne 0 -or $p.trysee -ne 0){throw 'Restricted or opaque config: not inspected'}
  if(($p.id.ToString()+'-'+$p.sid.ToString()+'-'+$p.nid.ToString()) -ne $sample.id){throw 'Episode mismatch'}
  $url=$p.url;$fact.publicConfig=$true
  for($depth=0;$depth -lt 4;$depth++){
   $uri=[uri]$url;if($uri.Scheme -ne 'https' -or @('setup.ffzy-ting.com','play.modujx10.com') -notcontains $uri.Host){throw 'Unapproved media host'}
   $r=Invoke-WebRequest -UseBasicParsing $url -UserAgent $ua -TimeoutSec 15
   $text=if($r.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($r.Content)}else{[string]$r.Content}
   if(-not $text.TrimStart().StartsWith('#EXTM3U')){throw 'Not HLS'}
   foreach($keyLine in @($text -split "`n"|Where-Object {$_ -match '^#EXT-X-(SESSION-)?KEY:'})){if($keyLine -notmatch 'METHOD=NONE(?:,|\s|$)'){throw 'Encrypted media: not followed'}}
   $fact.manifestLayers++;$fact.mediaHost=$uri.Host
   $first=@($text -split "`n"|ForEach-Object {$_.Trim()}|Where-Object {$_ -and -not $_.StartsWith('#')})[0]
   $next=[uri]::new($uri,$first).AbsoluteUri
   if($text.Contains('#EXT-X-STREAM-INF')){$url=$next;continue}
   $client=New-Object Net.Http.HttpClient;$client.Timeout=[TimeSpan]::FromSeconds(15);$client.DefaultRequestHeaders.TryAddWithoutValidation('User-Agent',$ua)|Out-Null
   try{$request=New-Object Net.Http.HttpRequestMessage([Net.Http.HttpMethod]::Get,$next);$request.Headers.Range=New-Object Net.Http.Headers.RangeHeaderValue(0,3);$response=$client.SendAsync($request,[Net.Http.HttpCompletionOption]::ResponseHeadersRead).GetAwaiter().GetResult();$fact.mediaGetStatus=[int]$response.StatusCode
    if(-not $response.IsSuccessStatusCode){throw 'Media GET rejected'};$stream=$response.Content.ReadAsStreamAsync().GetAwaiter().GetResult();try{$bytes=New-Object byte[] 4;$read=$stream.Read($bytes,0,4);$fact.headerBytesRead=$read;$fact.tsSync=($read -gt 0 -and $bytes[0] -eq 0x47)}finally{$stream.Dispose()};$response.Dispose()
   }finally{$client.Dispose()}
   $fact.success=$true;break
  }
 }catch{$fact.error=$_.Exception.Message}
 $facts+=$fact
}
$report=@{checked_at=[DateTimeOffset]::UtcNow.ToString('o');scope='Public plain free config + HLS GET + first four transport header bytes only. No full media, keys, cookies, Referer overrides or DRM';samples=$facts}
$utf8=New-Object Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../docs/qiyou-native-validation.json'),($report|ConvertTo-Json -Depth 7),$utf8)
$report|ConvertTo-Json -Depth 7
