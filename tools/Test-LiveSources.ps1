param([string]$Round='round1',[string]$OutputPath=(Join-Path ([IO.Path]::GetTempPath()) ('skylivetv-probe-'+[guid]::NewGuid()+'.json')),[string]$PlaylistPath=(Join-Path $PSScriptRoot '../app/src/main/assets/recommended.m3u'),[switch]$ProbeTsHeader)
$targets=@()
$lines=Get-Content -LiteralPath $PlaylistPath -Encoding utf8
for($i=0;$i -lt $lines.Count-1;$i++){
 if($lines[$i].StartsWith('#EXTINF:')){$targets+=@{Name=$lines[$i].Substring($lines[$i].IndexOf(',')+1);Url=$lines[$i+1]}}
}
$results=$targets | ForEach-Object -Parallel {
 $target=$_; $result=[ordered]@{name=$target.Name;url=$target.Url;checkedAt=[DateTime]::UtcNow.ToString('o');manifest=0;segmentHead=0;error=''}
 try {
  $url=$target.Url
  for($depth=0;$depth -lt 3;$depth++){
   $r=Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 8 -Headers @{'Cache-Control'='no-cache';'Pragma'='no-cache'}
   $body=if($r.Content -is [byte[]]){[Text.Encoding]::UTF8.GetString($r.Content)}else{[string]$r.Content}
   if(!$body.TrimStart().StartsWith('#EXTM3U')){throw 'Not an M3U manifest'}
   $result.manifest=[int]$r.StatusCode
   $next=($body -split "`n" | ForEach-Object {$_.Trim()} | Where-Object {$_ -and !$_.StartsWith('#')} | Select-Object -First 1)
   if(!$next){throw 'No media URI in manifest'}
   # Relative segment/variant paths are relative to the final redirected manifest.
   $baseUri=$r.BaseResponse.RequestMessage.RequestUri
   $nextUrl=[uri]::new($baseUri,$next).AbsoluteUri
   if($body.Contains('#EXT-X-STREAM-INF')){$url=$nextUrl;continue}
   $result.mediaSequence=if($body -match '#EXT-X-MEDIA-SEQUENCE:(\d+)'){$Matches[1]}else{''}
   $result.segmentUri=$nextUrl
   $result.endList=$body.Contains('#EXT-X-ENDLIST')
   $head=Invoke-WebRequest -Method Head -Uri $nextUrl -UseBasicParsing -TimeoutSec 8
   $result.segmentHead=[int]$head.StatusCode
   $result.segmentType=[string]$head.Headers['Content-Type']
   if($using:ProbeTsHeader){
    # Inspect only the four-byte transport header; never download media payload.
    $client=[Net.Http.HttpClient]::new();$client.Timeout=[TimeSpan]::FromSeconds(8)
    $request=[Net.Http.HttpRequestMessage]::new([Net.Http.HttpMethod]::Get,$nextUrl)
    $request.Headers.Range=[Net.Http.Headers.RangeHeaderValue]::new(0,3)
    $response=$null;$stream=$null
    try{
     $response=$client.SendAsync($request,[Net.Http.HttpCompletionOption]::ResponseHeadersRead).GetAwaiter().GetResult()
     $stream=$response.Content.ReadAsStreamAsync().GetAwaiter().GetResult()
     $bytes=New-Object byte[] 4;$count=0
     while($count -lt 4){$n=$stream.Read($bytes,$count,4-$count);if($n -eq 0){break};$count+=$n}
     $result.segmentGet=[int]$response.StatusCode
     $result.tsHeader=($count -eq 4 -and $bytes[0] -eq 0x47)
    }finally{if($stream){$stream.Dispose()};if($response){$response.Dispose()};$request.Dispose();$client.Dispose()}
   }
   break
  }
 }catch{$result.error=$_.Exception.Message}
 [pscustomobject]$result
} -ThrottleLimit 5
$results | Sort-Object name | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $OutputPath -Encoding utf8
$results | Sort-Object name | Select-Object name,manifest,segmentHead,mediaSequence,endList,error | ConvertTo-Json -Depth 4
