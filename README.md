# EV Connect: voice-first peer-to-peer EV charging

Java 17+, Spring Boot 3.5, Spring Data JPA, H2 (or MySQL), ZXing QR codes, Leaflet + OpenStreetMap, browser speech recognition. The mobile interface is served by the same app, so there is nothing separate to start.

## Run it

You need a **JDK 17 or newer** and an internet connection (the first start downloads libraries and takes a few minutes).

| System | Command |
|---|---|
| Windows | double-click `run.bat` |
| macOS / Linux | `./run.sh` |
| IntelliJ IDEA | open the folder, run `EvConnectApplication` |
| Maven installed | `mvn spring-boot:run` |

Open **http://localhost:8080** in Chrome or Edge. On a desktop, press F12 and choose the phone view.

Run tests: `mvn test`

## Demo accounts

Tap **Try as EV driver** (9000000001) or **Try as host** (9000000002). Use two browser tabs to play both sides. In demo mode the OTP is filled in on screen.

## Five-minute demo

1. Driver tab: keep the location on **Coimbatore**, tap the microphone and say "Show available chargers within 5 kilometres".
2. Say "Book the first one for one hour tomorrow at 10 a.m.", then "Yes, confirm".
3. Negotiation: open **Priya's Home Charger**, tap *Message and negotiate*, offer ₹12.
4. Host tab: open **Chats**, then Accept, Counter or Reject. (Her stations need manual action; most other sample hosts auto-reply.)
5. Driver books that station: the agreed price applies. Host approves it under **Bookings**.
6. Driver pays with UPI `demo@bank` (`fail@bank` shows a failed payment) and gets a receipt and QR code.
7. Host pastes the booking ID under **Dashboard > Check in a driver**, then taps *Charging finished*.
8. Driver rates the host. The host dashboard shows the revenue.

## Voice commands

- "Find the nearest EV charging station"
- "Show private chargers within 5 kilometres"
- "Cheapest fast CCS2 charger in Chennai"
- "Book the second one for 2 hours at 6 pm"
- "Navigate to the first one", "Show my bookings", "Emergency"
- Tamil: "அருகில் உள்ள சார்ஜிங் நிலையத்தைக் காட்டு"
- Hindi: "पास का चार्जिंग स्टेशन दिखाओ"

Telugu, Kannada and Malayalam are also recognised for basic commands. Voice replies are spoken only if your device has a voice for that language. On-screen menus are in English.

## How the nearest-station search works

1. **Spatial grid** (`geo/SpatialGrid.java`): stations are bucketed into 0.1° cells, so only cells touching the search circle are examined.
2. **Haversine distance** (`geo/GeoUtils.java`) for each candidate.
3. **k-nearest**: the radius doubles until k stations fall inside it.
4. Filters (connector, type, price, free points, power), then sort by distance, price or a weighted **best-match score** (`geo/StationRanker.java`).

Distance and time in the list are straight-line estimates. The Directions screen asks the public OSRM server for the road route.

## Layout

```
src/main/java/com/evconnect
  geo/      distance, spatial index, ranking
  voice/    multilingual command parser and spoken replies
  util/     charging calculator, chat privacy filter
  model/    database entities
  repo/     Spring Data repositories
  service/  sign-in, search, booking, payment, chat, voice, sample data
  web/      REST controllers, authentication, error handling
src/main/resources/static   mobile web interface
```

## Database

H2 is the default and needs no setup; data is kept in `./data`. Delete that folder to reset. For MySQL, set `DB_USER` and `DB_PASSWORD`, then run `mvn spring-boot:run -Dspring-boot.run.profiles=mysql`.

## Real and simulated

| Feature | Status |
|---|---|
| Search, booking, slot clash checks, negotiation, chat, reviews, QR, earnings | Working logic on the database |
| Speech-to-text and speech output | Browser Web Speech API (Chrome/Edge, needs internet and microphone permission) |
| Map and route | OpenStreetMap tiles and public OSRM demo server; Google Maps link for spoken navigation |
| OTP | Generated and verified, but **no SMS or e-mail is sent** |
| Payments and refunds | **Simulated**, no gateway, no money |
| Notifications and live availability | In-app, refreshed by polling; browser alerts while the tab is open |
| Support and emergency report | Saved only; 112 dial link is a real phone link |
| Stations and hosts | **Fictional sample data** |

## Before any public deployment

The app listens on `127.0.0.1` only, because demo mode reveals OTPs. To go live you need: `app.demo-mode=false` with a real SMS/e-mail provider (in `AuthService.sendOtp`), a payment gateway with server-side verification, HTTPS (phones require it for microphone and GPS), rate limiting, access-controlled image storage, host identity verification, and a paid or self-hosted map and routing service.

## Troubleshooting

- **Port 8080 in use:** change `server.port` in `application.properties`.
- **Microphone does nothing:** use Chrome or Edge at `http://localhost:8080` and allow the microphone. You can always type the command.
- **No stations shown:** your GPS location may be far from the sample data. Pick a city from the list.
- **Station closed:** office chargers open 07:00 to 22:00.
