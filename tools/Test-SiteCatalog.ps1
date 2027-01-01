$ErrorActionPreference='Stop'
$root='https://m.hdhjgc.cn'
$ua='NiuBTV/2.0 (https://github.com/juliaxu0923-dotcom/SkyLiveTV; public video catalog)'
$pages=@();$checks=@()
foreach($path in @('/','/vodtype/1.html','/vodtype/2.html','/vodtype/4.html')){
 $url=$root+$path;$r=Invoke-WebRequest -UseBasicParsing $url -UserAgent $ua -TimeoutSec 20;$html=$r.Content
 $items=@();$seen=@{}
 foreach($m in [regex]::Matches($html,'<a\s+[^>]*class="[^"]*macplus-vodlist__thumb[^>]*>(.*?)</a>','Singleline')){
  $a=$m.Value;$href=[regex]::Match($a,'href="(/voddetail/(\d+)\.html)"');if(-not $href.Success){continue};$id=$href.Groups[2].Value;if($seen[$id]){continue};$seen[$id]=$true
  $items+=@{id=$id;title=[Net.WebUtility]::HtmlDecode([regex]::Match($a,'title="([^"]*)"').Groups[1].Value);page=$root+$href.Groups[1].Value;poster=[Net.WebUtility]::HtmlDecode([regex]::Match($a,'data-original="([^"]*)"').Groups[1].Value);access=[regex]::Replace([regex]::Match($a,'<span[^>]*class="[^"]*pic-text[^"]*"[^>]*>(.*?)</span>','Singleline').Groups[1].Value,'<[^>]+>','')}
 }
 $next=[regex]::Match($html,'<a[^>]*href="([^"]+)"[^>]*title="下一页"[^>]*>');$nextUrl=if($next.Success){[uri]::new([uri]$url,$next.Groups[1].Value).AbsoluteUri}else{''}
 $pages+=@{url=$url;fetched_at=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds();items=$items;next=$nextUrl}
 $checks+=@{url=$url;status=$r.StatusCode;items=$items.Count;first=@($items|Select-Object -First 3|ForEach-Object {@{title=$_.title;page=$_.page}});next=$nextUrl}
}
$sample=@($pages[1].items|Select-Object -First 1)[0]
$detail=Invoke-WebRequest -UseBasicParsing $sample.page -UserAgent $ua -TimeoutSec 20
$links=@([regex]::Matches($detail.Content,'href="(/vodplay/'+$sample.id+'-\d+-\d+\.html)"')|ForEach-Object {$root+$_.Groups[1].Value}|Select-Object -Unique)
$samplePlayStatus=if($links.Count){(Invoke-WebRequest -UseBasicParsing -Method Head $links[0] -UserAgent $ua -TimeoutSec 20).StatusCode}else{0}
$anime=Invoke-WebRequest -UseBasicParsing ($root+'/voddetail/210.html') -UserAgent $ua -TimeoutSec 20
$animeLinks=@([regex]::Matches($anime.Content,'href="(/vodplay/210-\d+-\d+\.html)"')|ForEach-Object {$_.Groups[1].Value}|Select-Object -Unique)
$search=Invoke-WebRequest -UseBasicParsing ($root+'/vodsearch/-------------.html?wd=%E4%BB%99%E9%80%86') -UserAgent $ua -TimeoutSec 20
$report=@{checked_at=[DateTimeOffset]::UtcNow.ToString('o');scope='Public catalog HTML GET; sample watching page HEAD only; no player scripts or media extracted';pages=$checks;movie=@{title=$sample.title;detailStatus=$detail.StatusCode;watchingPages=$links.Count;watchPage=if($links.Count){$links[0]}else{''};watchHead=$samplePlayStatus};anime=@{title='仙逆';detailStatus=$anime.StatusCode;watchingPages=$animeLinks.Count};search=@{status=$search.StatusCode;browserVerificationRequired=$search.Content.Contains('_antispider');bypassed=$false}}
$utf8=New-Object Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../app/src/main/assets/vod_qiyou_seed.json'),(@{pages=$pages}|ConvertTo-Json -Depth 9 -Compress),$utf8)
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../docs/qiyou-validation.json'),($report|ConvertTo-Json -Depth 9),$utf8)
$report|ConvertTo-Json -Depth 6
