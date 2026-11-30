# NetAudit Pro – Kompletný Wi-Fi, BLE, LAN & 4G/5G Analyzátor pre Android

Kompletná diagnostická Android aplikácia pripravená na okamžité zostavenie (build) cez **GitHub Actions** bez potreby inštalácie Android Studia na PC.

## Ako získať inštalačný súbor (.apk) cez GitHub:
1. Vytvor na GitHube nový repozitár (napr. `NetAuditPro`).
2. Rozbaľ tento ZIP a nahraj všetky súbory a priečinky (vrátane skrytého priečinka `.github`) do koreňa repozitára.
3. Otvor záložku **Actions** v tvojom GitHub repozitári.
4. Počkaj cca 2–3 minúty, kým dobehne workflow **Build Android APK**.
5. Klikni na dokončený beh a v sekcii **Artifacts** stiahni `NetAuditPro-debug-apk`.

## Obsiahnuté moduly:
- **Wi-Fi Radar & Skener:** SSID, BSSID, skryté siete, dBm / %, odhad vzdialenosti v metroch (FSPL), frekvencia, pásmo (2.4 / 5 / 6 GHz), kanál, šírka (20–320 MHz), Wi-Fi 4 až Wi-Fi 7, zabezpečenie (Open/WEP/WPA/WPA2/WPA3), detekcia zraniteľného WPS, detekcia **Evil Twin** útokov, detekcia **Mesh** uzlov, výrobca podľa MAC (OUI) a GPS súradnice najsilnejšieho signálu.
- **Pripojená sieť & Výkon:** Lokálna IP, brána, maska, DNS servery, Link Speed, duálny Ping & Jitter & Packet Loss (zvlášť na router a zvlášť do internetu), Speedtest (Download/Upload), detekcia Captive Portálu, overenie DNS proti podvrhnutiu (DoH porovnanie), verejná IP + ISP/ASN + geolokácia (overenie VPN) a **Roaming Monitor**.
- **LAN Skener:** Zoznam zariadení v lokálnej sieti s IP, MAC a výrobcom.
- **Bluetooth (BLE) & Anti-Stalking Radar:** Typ zariadenia, batéria, Tx Power, vzdialenosť v metroch a detektor skrytých sledovacích zariadení (AirTag, SmartTag, Tile), ktoré sa pohybujú s tebou na rôznych GPS súradniciach.
- **Mobilná sieť (4G / 5G):** RSRP, RSRQ, SINR, Cell ID, 5G SA/NSA/LTE+ a frekvenčné pásmo (napr. B20, N78).
- **Toolbox:** Port Scanner rizikových portov (21, 22, 23, 80, 443, 445, 554, 3389, 8080), Wake-on-LAN (Magic Packet), Traceroute a WHOIS.
- **Export Auditu:** Generovanie PDF a HTML reportu jedným kliknutím.
