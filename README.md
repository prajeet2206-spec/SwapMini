# Swap Mini

**Android companion for manual colour changes on the Bambu Lab A1 mini**

See which spool to load next and how many swaps remain, even when two changes happen on one layer. Import a sliced plate from Bambu Studio to plan a print offline. Connect to the printer over local Wi-Fi for live progress and pause alerts.

[**Get Swap Mini 2.0 for Android**](downloads/SwapMini.apk) · [SHA-256 checksum](downloads/SHA256SUMS) · [Setup and troubleshooting](docs/guide.md) · [Build and test](docs/development.md)

<p>
  <img src="docs/print.png" width="30%" alt="Next filament and layer in the example print">
  <img src="docs/swaps.png" width="30%" alt="Four filament colours and the order of changes">
  <img src="docs/alert.png" width="30%" alt="Simulated printer pause with a reminder to check the next spool">
</p>

*These examples use demo data and a simulated printer.*

## Install

1. On Android 9 or later, open [SwapMini.apk](downloads/SwapMini.apk) and choose **Download raw file** if GitHub shows a file page.
2. Open the downloaded APK to install it. Only install builds you trust.
3. Open **Print** and use **Try next swap** to explore the demo. No printer connection is required.

## Print with a manual spool

1. In Bambu Studio, select the **A1 mini** and the correct nozzle. Assign the colours, slice by layer and check the first filament in Preview.
2. Export the sliced plate as a `.gcode.3mf` or `.gcode` file. Copy it to your phone and tap **Import**. Use the exact plate you intend to send.
3. In Studio, select **Print Plate → Multi-color with External** each time you send the job. The A1 mini handles the pauses. Swap Mini has read-only access and cannot start, pause or resume a print.
4. For alerts, open **Printer** on the same Wi-Fi network. Enter your printer details and allow notifications. Once printing starts, check the plate and layer count, then tap **Link current schedule**.
5. When the printer requests a swap, check its screen, load the correct spool and follow the printer prompts to resume. Tap **Log swap** in the app to advance the schedule.

**Seeing “Schedule unlinked”?** A live connection can show printer status without a matching schedule. Check that the imported plate was sliced for the A1 mini, the layer counts agree and printing has reached layer 1. If your file says P1S, export the A1 mini plate again before relying on colour reminders.

## Privacy and limitations

- Print files are read locally. The app keeps the current swap log, printer IP and serial on your device. The LAN code stays in memory for the connection.
- The optional monitor uses MQTT over TLS on the local network. Printer firmware, network settings and Android background restrictions can affect live reports. A pause can also mean a printer error. Check the printer before changing filament.
- This is an independent project with no affiliation to Bambu Lab. The downloadable APK is a locally signed build. The signing key is excluded.

See the [full guide](docs/guide.md) for file limits, privacy details and troubleshooting. The [developer notes](docs/development.md) cover Android Studio, offline builds, tests and protocol sources.
