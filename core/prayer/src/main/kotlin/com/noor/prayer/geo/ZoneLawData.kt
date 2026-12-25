package com.noor.prayer.geo

/**
 * The laws of the clock in the 419 zones Minhad uses, 87 of them, from 2020 on, by the release 2026f of IANA's time zone database (public
 * domain). Written by tools/geo/build_zone_law.py, which says how a line is read; never by hand. Read by [ZoneLaw].
 */
internal object ZoneLawData {
    const val VERSION = "2026f"
    const val LAWS = """Africa/Abidjan Africa/Accra Africa/Bamako Africa/Banjul Africa/Bissau Africa/Conakry Africa/Dakar Africa/Freetown Africa/Lome Africa/Monrovia Africa/Nouakchott Africa/Ouagadougou Africa/Sao_Tome America/Danmarkshavn Atlantic/Reykjavik Atlantic/St_Helena|0||
Africa/Addis_Ababa Africa/Asmara Africa/Dar_es_Salaam Africa/Djibouti Africa/Kampala Africa/Mogadishu Africa/Nairobi Antarctica/Syowa Asia/Aden Asia/Baghdad Asia/Bahrain Asia/Kuwait Asia/Qatar Asia/Riyadh Europe/Istanbul Europe/Kirov Europe/Minsk Europe/Moscow Europe/Simferopol Indian/Antananarivo Indian/Comoro Indian/Mayotte|180||
Africa/Algiers Africa/Bangui Africa/Brazzaville Africa/Douala Africa/Kinshasa Africa/Lagos Africa/Libreville Africa/Luanda Africa/Malabo Africa/Ndjamena Africa/Niamey Africa/Porto-Novo Africa/Tunis|60||
Africa/Blantyre Africa/Bujumbura Africa/Gaborone Africa/Harare Africa/Johannesburg Africa/Khartoum Africa/Kigali Africa/Lubumbashi Africa/Lusaka Africa/Maputo Africa/Maseru Africa/Mbabane Africa/Tripoli Africa/Windhoek Europe/Kaliningrad|120||
Africa/Cairo|120|gp2so:180|EET-2EEST,M4.5.5/0,M10.5.4/24
Africa/Casablanca Africa/El_Aaiun|60|fr0bc:0 fsazc:60 g20zc:0 g33vc:60 gctvc:0 ge4jc:60 gnujc:0 goxfc:60 gyv7c:0 gzy3c:60 h9o3c:0 hayrc:60 hkorc:0 hlrnc:60 hrdto:0|
Africa/Ceuta Arctic/Longyearbyen Europe/Amsterdam Europe/Andorra Europe/Belgrade Europe/Berlin Europe/Bratislava Europe/Brussels Europe/Budapest Europe/Busingen Europe/Copenhagen Europe/Gibraltar Europe/Ljubljana Europe/Luxembourg Europe/Madrid Europe/Malta Europe/Monaco Europe/Oslo Europe/Paris Europe/Podgorica Europe/Prague Europe/Rome Europe/San_Marino Europe/Sarajevo Europe/Skopje Europe/Stockholm Europe/Tirane Europe/Vaduz Europe/Vatican Europe/Vienna Europe/Warsaw Europe/Zagreb Europe/Zurich|60||CET-1CEST,M3.5.0,M10.5.0/3
Africa/Juba|180|fzw30:120|
America/Adak|-600||HST10HDT,M3.2.0,M11.1.0
America/Anchorage America/Juneau America/Metlakatla America/Nome America/Sitka America/Yakutat|-540||AKST9AKDT,M3.2.0,M11.1.0
America/Anguilla America/Antigua America/Aruba America/Barbados America/Blanc-Sablon America/Boa_Vista America/Campo_Grande America/Caracas America/Cuiaba America/Curacao America/Dominica America/Grenada America/Guadeloupe America/Guyana America/Kralendijk America/La_Paz America/Lower_Princes America/Manaus America/Marigot America/Martinique America/Montserrat America/Port_of_Spain America/Porto_Velho America/Puerto_Rico America/Santo_Domingo America/St_Barthelemy America/St_Kitts America/St_Lucia America/St_Thomas America/St_Vincent America/Tortola|-240||
America/Araguaina America/Argentina/Buenos_Aires America/Argentina/Catamarca America/Argentina/Cordoba America/Argentina/Jujuy America/Argentina/La_Rioja America/Argentina/Mendoza America/Argentina/Rio_Gallegos America/Argentina/Salta America/Argentina/San_Juan America/Argentina/San_Luis America/Argentina/Tucuman America/Argentina/Ushuaia America/Bahia America/Belem America/Cayenne America/Fortaleza America/Maceio America/Montevideo America/Paramaribo America/Punta_Arenas America/Recife America/Santarem America/Sao_Paulo Antarctica/Palmer Antarctica/Rothera Atlantic/Stanley|-180||
America/Asuncion|-180|fq590:-240 fw72o:-180 g1lh0:-240 g7fio:-180 gctx0:-240 ginyo:-180 go2d0:-240 gtweo:-180 gzat0:-240 h5cmo:-180|
America/Atikokan America/Bogota America/Cancun America/Cayman America/Eirunepe America/Guayaquil America/Jamaica America/Lima America/Panama America/Rio_Branco|-300||
America/Bahia_Banderas America/Merida America/Mexico_City America/Monterrey|-360|fql1c:-300 fwujo:-360 g1thc:-300 g8aro:-360 gd1xc:-300 gjj7o:-360|
America/Belize America/Costa_Rica America/El_Salvador America/Guatemala America/Managua America/Regina America/Swift_Current America/Tegucigalpa Pacific/Galapagos|-360||
America/Boise America/Cambridge_Bay America/Denver|-420||MST7MDT,M3.2.0,M11.1.0
America/Chicago America/Indiana/Knox America/Indiana/Tell_City America/Matamoros America/Menominee America/North_Dakota/Beulah America/North_Dakota/Center America/North_Dakota/New_Salem America/Rankin_Inlet America/Resolute|-360||CST6CDT,M3.2.0,M11.1.0
America/Chihuahua|-420|fql30:-360 fwulc:-420 g1tj0:-360 g8atc:-420 gd1z0:-360|
America/Ciudad_Juarez|-420|fppz0:-360 fx2dc:-420 g1670:-360 g8ilc:-420 gcen0:-360 gkhm0:-420|MST7MDT,M3.2.0,M11.1.0
America/Coyhaique|-180|fqkt0:-240 fvbyo:-180 g1t90:-240 g6keo:-180 gd1p0:-240 gi0mo:-180 goa50:-240 gt1ao:-180 gzqd0:-240 h4hio:-180|
America/Creston America/Dawson_Creek America/Fort_Nelson America/Hermosillo America/Phoenix|-420||
America/Dawson America/Whitehorse|-480|fpq0o:-420|
America/Detroit America/Grand_Turk America/Indiana/Indianapolis America/Indiana/Marengo America/Indiana/Petersburg America/Indiana/Vevay America/Indiana/Vincennes America/Indiana/Winamac America/Iqaluit America/Kentucky/Louisville America/Kentucky/Monticello America/Nassau America/New_York America/Port-au-Prince America/Toronto|-300||EST5EDT,M3.2.0,M11.1.0
America/Edmonton America/Inuvik|-420|fppz0:-360 fx2dc:-420 g1670:-360 g8ilc:-420 gcen0:-360 gjr1c:-420 gnn30:-360 guzhc:-420 gyvj0:-360 h67xc:-420 ha3z0:-360 hhgdc:-420 hlcf0:-360|
America/Glace_Bay America/Goose_Bay America/Halifax America/Moncton America/Thule Atlantic/Bermuda|-240||AST4ADT,M3.2.0,M11.1.0
America/Havana|-300|fppsc:-240 fx28c:-300 g160c:-240 g8igc:-300 gcegc:-240 gjqwc:-300 gnmwc:-240 guzcc:-300 gyvcc:-240 h67sc:-300 ha3sc:-240 hhg8c:-300 hlc8c:-240 i44wc:-300|CST5CDT,M3.2.0/0,M11.1.0/1
America/Los_Angeles America/Tijuana|-480||PST8PDT,M3.2.0,M11.1.0
America/Mazatlan|-420|fql30:-360 fwulc:-420 g1tj0:-360 g8atc:-420 gd1z0:-360 gjj9c:-420|
America/Miquelon|-180||<-03>3<-02>,M3.2.0,M11.1.0
America/Noronha Atlantic/South_Georgia|-120||
America/Nuuk|-180|fqcxo:-120 fwu9o:-180 g1ldo:-120 g8aho:-180 gctto:-120 gjixo:-180 go29o:-120|<-02>2<-01>,M3.5.0/-1,M10.5.0/0
America/Ojinaga|-420|fppz0:-360 fx2dc:-420 g1670:-360 g8ilc:-420 gcen0:-360|CST6CDT,M3.2.0,M11.1.0
America/Santiago|-180|fqkt0:-240 fvbyo:-180 g1t90:-240 g6keo:-180 gd1p0:-240 gi0mo:-180 goa50:-240|<-04>4<-03>,M9.1.6/24,M4.1.6/24
America/Scoresbysund|-60|fqcxo:0 fwu9o:-60 g1ldo:0 g8aho:-60 gctto:0 gjixo:-60 go29o:0 gurdo:-60|<-02>2<-01>,M3.5.0/-1,M10.5.0/0
America/St_Johns|-210||NST3:30NDT,M3.2.0,M11.1.0
America/Vancouver|-480|fpq0o:-420 fx2f0:-480 g168o:-420 g8in0:-480 gceoo:-420 gjr30:-480 gnn4o:-420 guzj0:-480 gyvko:-420 h67z0:-480 ha40o:-420 hhgf0:-480 hlcgo:-420|
America/Winnipeg|-360|fppxc:-300 fx2bo:-360 g165c:-300 g8ijo:-360 gcelc:-300 gjqzo:-360 gnn1c:-300 guzfo:-360 gyvhc:-300 h67vo:-360 ha3xc:-300 hhgbo:-360 hlcdc:-300|
Antarctica/Casey|660|fpp6o:480 fw6ip:660 g159o:480 g7eyp:660 gcdpo:480 ginep:660 gniyo:480|
Antarctica/Davis Asia/Bangkok Asia/Barnaul Asia/Ho_Chi_Minh Asia/Hovd Asia/Jakarta Asia/Krasnoyarsk Asia/Novokuznetsk Asia/Novosibirsk Asia/Phnom_Penh Asia/Pontianak Asia/Tomsk Asia/Vientiane Indian/Christmas|420||
Antarctica/DumontDUrville Asia/Ust-Nera Asia/Vladivostok Australia/Brisbane Australia/Lindeman Pacific/Chuuk Pacific/Guam Pacific/Port_Moresby Pacific/Saipan|600||
Antarctica/Macquarie Australia/Hobart Australia/Melbourne Australia/Sydney|660||AEST-10AEDT,M10.1.0,M4.1.0/3
Antarctica/Mawson Asia/Aqtau Asia/Aqtobe Asia/Ashgabat Asia/Atyrau Asia/Dushanbe Asia/Karachi Asia/Oral Asia/Qyzylorda Asia/Samarkand Asia/Tashkent Asia/Yekaterinburg Indian/Kerguelen Indian/Maldives|300||
Antarctica/McMurdo Pacific/Auckland|780||NZST-12NZDT,M9.5.0,M4.1.0/3
Antarctica/Troll|0||<+00>0<+02>-2,M3.5.0/1,M10.5.0/3
Antarctica/Vostok|420|gwano:300|
Asia/Almaty Asia/Qostanay|360|gyku0:300|
Asia/Amman|120|fqako:180 fwzoo:120 g1j0o:180 g884o:120 gbwco:180|
Asia/Anadyr Asia/Kamchatka Pacific/Funafuti Pacific/Kwajalein Pacific/Majuro Pacific/Nauru Pacific/Tarawa Pacific/Wake Pacific/Wallis|720||
Asia/Baku Asia/Dubai Asia/Muscat Asia/Tbilisi Asia/Yerevan Europe/Astrakhan Europe/Samara Europe/Saratov Europe/Ulyanovsk Indian/Mahe Indian/Mauritius Indian/Reunion|240||
Asia/Beirut|120||EET-2EEST,M3.5.0/0,M10.5.0/0
Asia/Bishkek Asia/Dhaka Asia/Omsk Asia/Thimphu Asia/Urumqi Indian/Chagos|360||
Asia/Brunei Asia/Hong_Kong Asia/Irkutsk Asia/Kuala_Lumpur Asia/Kuching Asia/Macau Asia/Makassar Asia/Manila Asia/Shanghai Asia/Singapore Asia/Taipei Asia/Ulaanbaatar Australia/Perth|480||
Asia/Chita Asia/Dili Asia/Jayapura Asia/Khandyga Asia/Pyongyang Asia/Seoul Asia/Tokyo Asia/Yakutsk Pacific/Palau|540||
Asia/Colombo Asia/Kolkata|330||
Asia/Damascus|120|fqako:180 fwzn0:120 g1j0o:180 g8830:120 gcrgo:180|
Asia/Famagusta Asia/Nicosia Europe/Athens Europe/Bucharest Europe/Helsinki Europe/Kyiv Europe/Mariehamn Europe/Riga Europe/Sofia Europe/Tallinn Europe/Vilnius|120||EET-2EEST,M3.5.0/3,M10.5.0/4
Asia/Gaza Asia/Hebron|120|fqboo:180 fwt0o:120 g1k4o:180 g884o:120 gctoo:180 gjhqc:120 gp400:180 guq6c:120 h04o0:180 h5ymc:120 hb5c0:180 hh72c:120 hly80:180 hsfic:120 hx6o0:180 i3vqc:120 i8f40:180 if46c:120 ijnk0:180 iqcmc:120 iv3s0:180 j1l2c:120 j6c80:180 jctic:120 jhko0:180 jo9qc:120 jst40:180 jzi6c:120 k41k0:180 kaqmc:120 kfa00:180 klz2c:120 kqq80:180 kwzqc:120 l1yo0:180 l80ec:120 ld740:180 litac:120 lofk0:180 lttyc:120 lzo00:180 m4muc:120 m65c0:180 m6d2c:120 mb480:180 mfnic:120 mgy80:180 mhlic:120 mmco0:180 mqo6c:120 mryw0:180 mstyc:120 mxl40:180 n1h2c:120 n2zk0:180 n42ec:120 n8tk0:180 nchqc:120 ndsg0:180 nfimc:120 nk200:180 nniec:120 not40:180 nqr2c:120 nvag0:180 nybac:120 nzts0:180 o1zic:120 o6qo0:180 o9byc:120 oamo0:180 od7yc:120 ohz40:180 ok4uc:120 olnc0:180 oogec:120 ot7k0:180 ov5ic:120 owg80:180 ozwmc:120 p4g00:180 p666c:120 p7gw0:180 pb52c:120 pfog0:180 pgz2c:120 pihk0:180 pmdic:120 pr4o0:180 przqc:120 ptag0:180 pxlyc:120 q2d40:180 q2smc:120 q4b40:180 q8uec:120 qdlk0:180 qdtac:120 qfbs0:180 qk2uc:120 qq4o0:180 qvj2c:120 r15c0:180 r6ric:120 rby80:180 rhzyc:120 rmyw0:180 rt8ec:120 rxzk0:180 s4guc:120 s9800:180 sfx2c:120 skgg0:180 sr5ic:120 svow0:180 t2dyc:120 t6xc0:180 tdmec:120 tidk0:180 touuc:120 ttm00:180 u03ac:120 u4ug0:180 ubjic:120 ug2w0:180 umryc:120 urbc0:180 uxsmc:120 v2rk0:180 v8tac:120 ve000:180 vjtyc:120 vp8g0:180 vumuc:120 w0gw0:180 w5nic:120 w6y80:180 w75yc:120 wbpc0:180 wgo6c:120 whyw0:180 wieec:120 wmxs0:180 wrh2c:120 wszk0:180 wtmuc:120 wye00:180 x2hqc:120 x3sg0:180 x4vac:120 x9mg0:180 xdamc:120 xet40:180 xg3qc:120 xkuw0:180 xobac:120 xpts0:180 xrjyc:120 xw3c0:180 xzbyc:120 y0mo0:180 y2sec:120 y7bs0:180 ya4uc:120 ybnc0:180 ye0uc:120 yis00:180 yl5ic:120 ymg80:180 yp9ac:120 yu0g0:180 yw66c:120 yxgw0:180 z0hqc:120 z58w0:180 z6z2c:120 z8hk0:180 zbq6c:120 zghc0:180 zhzqc:120 zjag0:180 zn6ec:120 zrps0:180 zssmc:120 zub40:180 zyeuc:120 102y80:180 103tac:120 105bs0:180 109nac:120 10eeg0:180 10etyc:120 10g4o0:180 10kvqc:120|EET-2EEST,M3.4.4/50,M10.4.4/50
Asia/Jerusalem|120||IST-2IDT,M3.4.4/26,M10.5.0
Asia/Kabul|270||
Asia/Kathmandu|345||
Asia/Magadan Asia/Sakhalin Asia/Srednekolymsk Pacific/Bougainville Pacific/Efate Pacific/Guadalcanal Pacific/Kosrae Pacific/Noumea Pacific/Pohnpei|660||
Asia/Tehran|210|fq3u6:270 fvs8i:210 g1ei6:270 g72wi:210 gco26:270 gicgi:210|
Asia/Yangon Indian/Cocos|390||
Atlantic/Azores|-60||<-01>1<+00>,M3.5.0/0,M10.5.0/1
Atlantic/Canary Atlantic/Faroe Atlantic/Madeira Europe/Lisbon|0||WET0WEST,M3.5.0/1,M10.5.0
Atlantic/Cape_Verde Etc/GMT+1|-60||
Australia/Adelaide Australia/Broken_Hill|630||ACST-9:30ACDT,M10.1.0,M4.1.0/3
Australia/Darwin|570||
Australia/Eucla|525||
Australia/Lord_Howe|660||<+1030>-10:30<+11>-11,M10.1.0,M4.1.0
Europe/Chisinau|120|fqcw0:180 fwu80:120 g1lc0:180 g8ag0:120|EET-2EEST,M3.5.0/3,M10.5.0/4
Europe/Dublin|0||IST-1GMT0,M10.5.0,M3.5.0/1
Europe/Guernsey Europe/Isle_of_Man Europe/Jersey Europe/London|0||GMT0BST,M3.5.0/1,M10.5.0
Europe/Volgograd|240|fys4o:180|
Pacific/Apia|840|fqk7c:780 fvync:840 g1snc:780|
Pacific/Chatham|825||<+1245>-12:45<+1345>,M9.5.0/2:45,M4.1.0/3:45
Pacific/Easter|-300|fqkt0:-360 fvbyo:-300 g1t90:-360 g6keo:-300 gd1p0:-360 gi0mo:-300 goa50:-360|<-06>6<-05>,M9.1.6/22,M4.1.6/22
Pacific/Fakaofo Pacific/Kanton Pacific/Tongatapu|780||
Pacific/Fiji|780|fnyvc:720 fyjzc:780 fzf3c:720|
Pacific/Gambier|-540||
Pacific/Honolulu Pacific/Rarotonga Pacific/Tahiti|-600||
Pacific/Kiritimati|840||
Pacific/Marquesas|-570||
Pacific/Midway Pacific/Niue Pacific/Pago_Pago|-660||
Pacific/Norfolk|720||<+11>-11<+12>,M10.1.0,M4.1.0/3
Pacific/Pitcairn|-480||"""
}
