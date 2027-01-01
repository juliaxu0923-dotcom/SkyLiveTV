$ErrorActionPreference='Stop'
$root='https://m.hdhjgc.cn'
$seedPath=Join-Path $PSScriptRoot '../app/src/main/assets/vod_qiyou_seed.json'
$seed=Get-Content $seedPath -Raw -Encoding UTF8 | ConvertFrom-Json
$pages=@($seed.pages);$before=@{};foreach($p in $pages){foreach($i in $p.items){$before[$i.id]=$i.title}}
$requests=0
function Read-PublicPage([string]$url){
 Start-Sleep -Seconds 2
 $r=Invoke-WebRequest -UseBasicParsing $url -TimeoutSec 20
 $t=$r.Content;if($t.Contains('_antispider')){throw 'Browser verification required; not bypassed'}
 $seen=@{};$items=@()
 $cards=@([regex]::Matches($t,'<a\s+[^>]*class="[^"]*macplus-vodlist__thumb[^>]*>(.*?)</a>','Singleline'))
 foreach($ul in [regex]::Matches($t,'<ul[^>]*class="[^"]*macplus-vodlist__rank[^"]*"[^>]*>(.*?)</ul>','Singleline')){$cards+=@([regex]::Matches($ul.Groups[1].Value,'<a[^>]*href="/voddetail/[^>]*>(.*?)</a>','Singleline'))}
 foreach($m in $cards){$a=$m.Value;$href=[regex]::Match($a,'href="(/voddetail/(\d+)\.html)"');if(-not $href.Success){continue};$id=$href.Groups[2].Value;if($seen[$id]){continue};$title=[Net.WebUtility]::HtmlDecode([regex]::Match($a,'title="([^"]*)"').Groups[1].Value);if(-not $title){continue};$seen[$id]=$true
  $items+=@{id=$id;title=$title;page=$root+$href.Groups[1].Value;poster=[Net.WebUtility]::HtmlDecode([regex]::Match($a,'data-original="([^"]*)"').Groups[1].Value);access=[regex]::Replace([regex]::Match($a,'<span[^>]*class="[^"]*(pic-text|text-muted)[^"]*"[^>]*>(.*?)</span>','Singleline').Groups[2].Value,'<[^>]+>','')}
 }
 $next=[regex]::Match($t,'<a[^>]*href="([^"]+)"[^>]*title="下一页"[^>]*>');$nextUrl=if($next.Success){[uri]::new([uri]$url,$next.Groups[1].Value).AbsoluteUri}else{''}
 return @{url=$url;fetched_at=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds();items=$items;next=$nextUrl}
}
foreach($path in @('/label/all-top.html','/label/all-new.html')){$pages+=Read-PublicPage ($root+$path);$requests++}
foreach($first in @($seed.pages|Where-Object {$_.url -match '/vodtype/'})){
 $next=$first.next
 for($n=0;$n -lt 2 -and $next;$n++){$p=Read-PublicPage $next;$pages+=$p;$next=$p.next;$requests++}
}
$unique=@{};foreach($p in $pages){foreach($i in $p.items){$unique[$i.id]=$i.title}}
$newTitles=@();foreach($id in $unique.Keys){if(-not $before.ContainsKey($id)){$newTitles+=@{id=$id;title=$unique[$id]}}}
$report=@{checked_at=[DateTimeOffset]::UtcNow.ToString('o');draftOnly=$true;requests=$requests;delaySeconds=2;pages=$pages.Count;before=$before.Count;indexed=$unique.Count;xianNi=($unique['210'] -eq '仙逆');unvisitedSamples=@($newTitles|Sort-Object id|Select-Object -First 8);scope='Public rank/new pages and two following pages per category only; no verification bypass or player/media extraction'}
$utf8=New-Object Text.UTF8Encoding($false)
[IO.File]::WriteAllText($seedPath,(@{pages=$pages}|ConvertTo-Json -Depth 9 -Compress),$utf8)
[IO.File]::WriteAllText((Join-Path $PSScriptRoot '../docs/qiyou-search-draft.json'),($report|ConvertTo-Json -Depth 6),$utf8)
$report|ConvertTo-Json -Depth 5
