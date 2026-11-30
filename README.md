# NetAudit Pro v2.0 – Kompletný Wi-Fi, BLE, LAN, 4G/5G & Security Analyzátor pre Android

Plná edícia so všetkými pokročilými modulmi pripravená na zostavenie (.apk) cez **GitHub Actions**.

## Čo všetko obsahuje verzia 2.0:
1. **Wi-Fi & BLE Radar + Graf zarušenia kanálov (Channel Graph):**
   - Kruhový radar so vzdialenosťou v metroch (FSPL), dBm / %, Wi-Fi 4 až Wi-Fi 7, šírka 20–320 MHz, výrobca (OUI), GPS súradnice najsilnejšieho signálu.
   - Interaktívny graf prekrývajúcich sa kanálov v pásmach **2.4 GHz** a **5 GHz** + automatické odporúčanie najmenej zarušeného kanála.
   - Detekcia **Evil Twin**, zraniteľného **WPS**, **Mesh** uzlov a **Anti-Stalking BLE radaru** (AirTag / SmartTag / Tile).
2. **Wi-Fi Heatmap (Tepelná mapa pokrytia):**
   - Načítanie fotky pôdorysu bytu/domu (alebo použitie čistej mriežky), meranie bodov signálu ťuknutím na mapu a vykreslenie farebných zón pokrytia.
3. **Pripojená sieť, LAN (mDNS/SSDP) & Router prístup:**
   - Lokálna IP, brána, maska, DNS integrita (DoH), duálny Ping & Jitter & Loss, Speedtest, verejná IP/ISP, Roaming Monitor.
   - Rozšírený LAN skener kombinujúci ping sweep, ARP tabuľku a **mDNS (`NsdManager`)** pre rozpoznanie názvov Smart TV, tlačiarní a IoT zariadení.
   - Tlačidlo **Otvoriť nastavenia routera** v prehliadači a generátor **Wi-Fi QR kódu** pre rýchle zdieľanie hesla.
4. **Toolbox, SSL/MITM Inšpektor & 4G/5G Telemetria:**
   - Port Scanner, Wake-on-LAN, Traceroute, WHOIS.
   - **SSL/TLS & MITM Inšpektor:** Kontrola platnosti certifikátu, vydavateľa a odhalenie podvrhnutia (Man-in-the-Middle).
   - Živá 4G/5G telemetria (RSRP, RSRQ, SINR, Cell ID, pásmo B20/N78).
5. **Strážca siete na pozadí (Watchdog Service) & Export Auditu:**
   - Služba na pozadí upozorňujúca notifikáciou na Evil Twin útok alebo neznámy BLE sledovač.
   - Export kompletného **PDF** a **HTML** auditu.
