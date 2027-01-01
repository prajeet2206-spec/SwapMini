# Swap Mini user guide

[Back to Swap Mini](../README.md)

## First print

1. Open **Print**. The built-in practice schedule starts on orange. Use **Try next swap** twice to see two changes on layer 21. The curved arrow undoes the last entry.
2. In Bambu Studio on your computer, open a coloured model. Select the A1 mini, assign the actual filaments and slice by layer. Check the order and total filament changes in Preview. For a first test, use a small sign with one colour change.
3. Export the **sliced plate** and copy the resulting `.gcode.3mf` or `.gcode` to your phone. An STL or an unsliced project has no print sequence. In **Print → Import**, open the export. Select the plate if the archive has more than one. Confirm the preview. The app saves one schedule at a time.
4. In **Swaps**, match the F numbers to the Studio filament list. Colours are approximated from hex codes. Rename a spool or correct its swatch by tapping the pencil. Check the first tool, every swap and their order against the Studio preview.
5. **Enable the pauses in Bambu Studio**. Choose **Print Plate → Multi-color with External** (also labelled **External Multi-color Printing** on some versions). Check the option every time you send the job. Use the same sliced plate and no AMS. If absent, check A1 mini firmware 01.08.00.00 or later and Studio 2.5.2.65 or later. Opening a file on your phone cannot turn this option on.
6. Follow the A1 mini screen for the starting spool. When a change is requested, check the reason and filament number, follow its unload, load and resume prompts, then log that swap in the app. Multiple changes can occur on one layer. Tapping **Log swap** advances only the tracker. Tap a schedule row to correct your place.
7. **Printer** is optional. The phone and A1 mini must be on the same trusted Wi-Fi with local printer access available. Enter the private IPv4 address, serial and LAN access code from your printer. Keep the code private when sharing screenshots or filing an issue. Allow notifications. Try **Test notification**. Keep the app in Recents while monitoring.
8. When the printer is running, select **Link current schedule**. Confirm the job, plate, current layer and swap log match. An equal layer count alone does not prove it is the same file. An imported non-demo schedule, known first tool, live layer and matching total are required. The app unlinks on connection loss, a detected restart, changed job or print completion. Relink after reconnecting.

## Capabilities and limitations

- The firmware handles the timing of pauses. The app never uploads, rewrites or executes print instructions. It does not send pause, resume, motion, heat or material commands. This matters with multiple swaps on a single layer.
- Any reported PAUSE can generate an alert. A printer error or empty spool can also cause one. When linked, the app can remind you one layer before a planned swap and suggest the next colour near a pause. Wait for the printer screen. Report delays, sleep or a dropped connection can result in missed alerts. The phone never moves the log forward automatically.
- Selected and decompressed file limit is 384 MiB each. Standard Bambu Studio layer comments, M73 L, T0 through T63, standard project settings and filament metadata are supported. Large jobs with more than 19,999 swaps, print-by-object and unsliced projects are unsupported. Custom profiles, missing tool commands and different slicers may produce incomplete results. M73 estimates exclude your time changing filament.
- **Disconnected** still allows local tracking. If LAN status is unavailable, check the local IPv4 address, network isolation, printer time, serial and firmware support. LAN-only operation may affect Bambu Handy. The app cannot override printer access restrictions. No network connection is needed for the schedule.
- To remove the saved IP and serial, disconnect and press **Forget printer**. To replace the current log, use **Guide → Start demo** or import another file. Clear the app's storage to remove all saved data. A temporary private file is used during import. A successful import keeps only the schedule and labels. Android may retain cache files if an import is interrupted.
- The connection uses TLS to the supplied private IP on port 8883. It checks the BBL trust chain and serial before sending the LAN code. The code is held in process memory for the connection, including short retries. No cloud sign-in, analytics or password storage. Network and foreground connected-device permissions are for monitoring. The app does not change Wi-Fi settings.
- The schedule sharing button opens the Android chooser with a plain-text summary of the first 500 swaps. No sharing happens in the background.
