# Ibrahims Auto — OBD-II Diagnostic App v2.1 — corrected build

Customized Android OBD-II scanner for Bluetooth Classic ELM327 adapters.

## Included
- Ibrahims Auto branded dark/red dashboard using the supplied logo
- Bluetooth Classic ELM327 pairing/connection and adapter test
- ELM327 initialization and automatic standard OBD-II protocol selection
- Stored DTCs — Mode 03
- Pending DTCs — Mode 07
- Permanent DTCs — Mode 0A
- Scan all DTC categories
- Clear emission-related DTCs — Mode 04, with confirmation
- DTC decoding for P/C/B/U codes and expanded common descriptions
- Engine Diagnostics page: misfire monitor and ignition-related DTC view
- Live data: RPM, speed, coolant, intake air, throttle, load, STFT and LTFT
- Live RPM graph with Start / Stop / Read Once controls
- Freeze-frame request — Mode 02 PID 02
- O2 sensor PID scan
- I/M readiness — Mode 01 PID 01
- Vehicle information — VIN (09 02), calibration ID (09 04), CVN (09 06), protocol
- Custom Mode 01 PID storage and reading
- Connection screen and adapter test
- Settings and About pages
- Android 12+ Nearby Devices permission handling

## Important compatibility limitation
Generic ELM327 + standard OBD-II does not provide universal access to every ECU on every vehicle. ABS, SRS/airbag, transmission, body modules, coding, adaptations, bidirectional controls, manufacturer-specific PIDs and proprietary misfire counters require vehicle-specific protocols and sometimes enhanced hardware. The app is designed to be a strong standard OBD-II foundation that can later be extended with manufacturer-specific modules.

## Build
1. Open the `IbrahimsAuto` folder in Android Studio.
2. Use JDK 17 (recommended) with the supplied Gradle/Android setup.
3. Let Gradle sync.
4. Build > Make Project.
5. Pair a Bluetooth Classic ELM327 in Android Settings.
6. Run on the phone and grant Nearby Devices permission.
7. Open Connection and select the paired adapter.

The current source is intentionally dependency-light so it can be opened in Android Studio without adding a large UI framework.
