# Geräteanalyse: SEI Robotics WZONE

Erstellt: 2026-12-12T19:06:40 (nur lesend, per ADB)

| Eigenschaft | Wert |
|---|---|
| Android | 14 (SDK 34, Patch 2026-01-05) |
| Gerät | HND / SEI600BT4 |
| Fingerprint | `BOTECH/SEI600BT4/HND:14/UKG3.240613.001/7620:user/release-keys` |
| SoC | sm1 (amlogic), 4 Kerne, Teile 0xd05 |
| ABI | armeabi-v7a,armeabi |
| RAM | 1928 MB gesamt, 531 MB verfügbar beim Auslesen |
| Anzeige | Physical size: 1920x1080, Physical density: 320 |
| Pakete | 136 gesamt, 131 System, 5 Nutzer, 1 deaktiviert |

## Aktive Rollen und zuständige Komponenten

- `android.app.role.ASSISTANT`: com.google.android.katniss
- `android.app.role.BROWSER`: com.android.tv.frameworkpackagestubs
- `android.app.role.HOME`: com.google.android.tvlauncher
- `android.app.role.SYSTEM_ACTIVITY_RECOGNIZER`: com.google.android.gms
- `android.app.role.SYSTEM_BLUETOOTH_STACK`: com.android.bluetooth
- `android.app.role.SYSTEM_CONTACTS`: com.android.tv.frameworkpackagestubs
- `android.app.role.SYSTEM_DOCUMENT_MANAGER`: com.android.tv.frameworkpackagestubs
- `android.app.role.SYSTEM_FINANCED_DEVICE_CONTROLLER`: com.android.devicelockcontroller
- `android.app.role.SYSTEM_SETTINGS_INTELLIGENCE`: com.android.settings.intelligence
- `android.app.role.SYSTEM_SHELL`: com.android.shell
- `android.app.role.SYSTEM_SPEECH_RECOGNIZER`: com.google.android.tts
- `android.app.role.SYSTEM_TELEVISION_NOTIFICATION_HANDLER`: com.google.android.tvrecommendations
- `android.app.role.SYSTEM_TELEVISION_REMOTE_SERVICE`: com.google.android.tv.remote.service
- `android.app.role.SYSTEM_UI`: com.android.systemui

| Zweck | Komponenten |
|---|---|
| accessibility | `com.google.android.marvin.talkback/.TalkBackService`<br>`com.google.android.marvin.talkback/com.android.switchaccess.SwitchAccessService` |
| app_details | `com.android.tv.settings/.device.apps.AppManagementActivity` |
| assist | `com.google.android.katniss/com.google.android.apps.tvsearch.app.launch.trampoline.SearchActivityTrampoline` |
| bluetooth_settings | – |
| display_settings | – |
| dream | `com.android.dreams.basic/.Colors`<br>`com.google.android.backdrop/.Backdrop`<br>`com.neilturner.aerialviews/.ui.screensaver.DreamActivity`<br>`org.jellyfin.androidtv/.integration.dream.LibraryDreamService` |
| dream_settings | – |
| home | `com.google.android.tvlauncher/.MainActivity`<br>`com.android.tv.settings/.system.FallbackHome` |
| ime | `com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME`<br>`com.google.android.tts/com.google.android.apps.speech.tts.googletts.settings.asr.voiceime.VoiceInputMethodService`<br>`com.google.android.tv.remote.service/.ImeBridgeService` |
| install_package | – |
| notification_listener | `com.google.android.tvrecommendations/.NotificationsService`<br>`com.neilturner.aerialviews/.services.NotificationService` |
| recognition | `com.google.android.katniss/com.google.android.apps.tvsearch.voice.recognition.KatnissRecognitionService`<br>`com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService` |
| recognize_speech | `com.google.android.katniss/com.google.android.apps.tvsearch.voice.voiceinput.VoiceInputActivity`<br>`com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSActivity` |
| search_long_press | `com.google.android.katniss/com.google.android.apps.tvsearch.app.launch.trampoline.SearchActivityTrampoline` |
| settings | `com.android.tv.settings/.MainSettings` |
| sound_settings | `com.android.tv.settings/.device.displaysound.DisplaySoundActivity`<br>`com.droidlogic.tv.settings/.SoundActivity` |
| tts | `com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTtsService` |
| tv_input | `org.dtvkit.inputsource/.DtvkitTvInput`<br>`com.droidlogic.tvinput/.services.Hdmi1InputService`<br>`com.droidlogic.tvinput/.services.Hdmi2InputService`<br>`com.droidlogic.tvinput/.services.Hdmi3InputService`<br>`com.droidlogic.tvinput/.services.Hdmi4InputService`<br>`com.droidlogic.tvinput/.services.AV1InputService`<br>`com.droidlogic.tvinput/.services.AV2InputService`<br>`com.droidlogic.tvinput/.services.DTVInputService`<br>`com.droidlogic.tvinput/.services.ATVInputService`<br>`com.droidlogic.tvinput/.services.ADTVInputService`<br>`com.droidlogic.tvinput/.services.SPDIFInputService`<br>`com.droidlogic.tvinput/.services.AUXInputService`<br>`com.droidlogic.tvinput/.services.ArcInputService`<br>`de.prosiebensat1digital.seventv/.launcher.utils.LiveTvInputService` |
| voice_command | – |
| voice_interaction | `com.google.android.katniss/.search.serviceapi.KatnissVoiceInteractionService` |
| web_search | `com.google.android.katniss/com.google.android.apps.tvsearch.app.launch.trampoline.SearchActivityTrampoline` |
| wifi_settings | `com.android.tv.settings/.connectivity.NetworkActivity` |

## Relevante Einstellungen

- `secure/screensaver_enabled` = `1`
- `secure/screensaver_components` = `org.jellyfin.androidtv/org.jellyfin.androidtv.integration.dream.LibraryDreamService`
- `secure/screensaver_activate_on_sleep` = `1`
- `secure/voice_interaction_service` = `com.google.android.katniss/.search.serviceapi.KatnissVoiceInteractionService`
- `secure/voice_recognition_service` = `com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService`
- `secure/assistant` = `com.google.android.katniss/.search.serviceapi.KatnissVoiceInteractionService`
- `secure/default_input_method` = `com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME`
- `secure/enabled_input_methods` = `com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME;-987746381:com.google.android.tts/com.google.android.apps.speech.tts.googletts.settings.asr.voiceime.VoiceInputMethodService`
- `secure/enabled_accessibility_services` = `null`
- `secure/accessibility_enabled` = `0`
- `global/hdmi_control_enabled` = `1`
- `global/hdmi_control_auto_wakeup_enabled` = `null`
- `global/hdmi_control_auto_device_off_enabled` = `1`
- `global/adb_wifi_enabled` = `1`
- `global/package_verifier_enable` = `null`

## Eingabegeräte

- virtual-remote (bus=0x0006, vendor=0x18d1, product=0x0100, version=0x0001, bluetoothAddress=<not set>) → `/product/usr/keylayout/virtual-remote.kl`
- B21 Keyboard (bus=0x0005, vendor=0x0957, product=0x0006, version=0x0011, bluetoothAddress=<entfernt>) → `/vendor/usr/keylayout/Vendor_0957_Product_0006.kl`
- vad_keypad (bus=0x0010, vendor=0x0001, product=0x0001, version=0x0100, bluetoothAddress=<not set>) → `/vendor/usr/keylayout/Vendor_0001_Product_0001.kl`
- input_ethrcu (bus=0x0010, vendor=0x0001, product=0x0001, version=0x0100, bluetoothAddress=<not set>) → `/vendor/usr/keylayout/Vendor_0001_Product_0001.kl`
- cec_input (bus=0x0010, vendor=0x1b8e, product=0x0cec, version=0x0001, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`
- ir_keypad (bus=0x0010, vendor=0x0001, product=0x0001, version=0x0100, bluetoothAddress=<not set>) → `/vendor/usr/keylayout/Vendor_0001_Product_0001.kl`
- gpio_keypad_sei (bus=0x0010, vendor=0x0002, product=0x0022, version=0x0100, bluetoothAddress=<not set>) → `/vendor/usr/keylayout/Vendor_0002_Product_0022.kl`
- LiteOn Lenovo Calliope USB Keyboard System Control (bus=0x0003, vendor=0x17ef, product=0x608c, version=0x0111, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`
- LiteOn Lenovo Calliope USB Keyboard (bus=0x0003, vendor=0x17ef, product=0x608c, version=0x0111, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`
- LiteOn Lenovo Calliope USB Keyboard Consumer Control (bus=0x0003, vendor=0x17ef, product=0x608c, version=0x0111, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`
- input_btrcu (bus=0x0010, vendor=0x0001, product=0x0001, version=0x0100, bluetoothAddress=<not set>) → `/vendor/usr/keylayout/Vendor_0001_Product_0001.kl`
- virtual-remote (bus=0x0006, vendor=0x18d1, product=0x0100, version=0x0001, bluetoothAddress=<not set>) → `/product/usr/keylayout/virtual-remote.kl`
- virtual-search (bus=0x0006, vendor=0x18d1, product=0x0100, version=0x0001, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`
- Virtual (bus=0x0000, vendor=0x0000, product=0x0000, version=0x0000, bluetoothAddress=<not set>) → `/system/usr/keylayout/Generic.kl`

## Features

`android.hardware.audio.output`, `android.hardware.bluetooth`, `android.hardware.bluetooth_le`, `android.hardware.camera.any`, `android.hardware.camera.external`, `android.hardware.ethernet`, `android.hardware.gamepad`, `android.hardware.hardware_keystore=300`, `android.hardware.hdmi.cec`, `android.hardware.keystore.app_attest_key`, `android.hardware.location`, `android.hardware.location.network`, `android.hardware.opengles.aep`, `android.hardware.ram.normal`, `android.hardware.screen.landscape`, `android.hardware.security.model.compatible`, `android.hardware.type.television`, `android.hardware.usb.host`, `android.hardware.vulkan.compute`, `android.hardware.vulkan.level=1`, `android.hardware.vulkan.version=4206592`, `android.hardware.wifi`, `android.hardware.wifi.direct`, `android.hardware.wifi.passpoint`, `android.software.adoptable_storage`, `android.software.app_enumeration`, `android.software.app_widgets`, `android.software.autofill`, `android.software.backup`, `android.software.cant_save_state`, `android.software.cts`, `android.software.device_lock`, `android.software.erofs`, `android.software.file_based_encryption`, `android.software.incremental_delivery=2`, `android.software.input_methods`, `android.software.ipsec_tunnels`, `android.software.leanback`, `android.software.leanback_only`, `android.software.live_tv`, `android.software.opengles.deqp.level=132580097`, `android.software.sdksandbox.sdk_install_work_profile`, `android.software.securely_removes_users`, `android.software.verified_boot`, `android.software.voice_recognizers`, `android.software.vulkan.deqp.level=132580097`, `android.software.webview`, `com.amazon.amazonvideo.livingroom.feature.AV_TARGET`, `com.google.android.apps.mediashell.cast_core`, `com.google.android.apps.mediashell.vp9_mirror`, `com.google.android.feature.GLOBAL_ASSIST_TRIGGERING`, `com.google.android.feature.katniss.do_not_mute_standby`, `com.google.android.software.cast_receiver`, `com.google.android.tv.installed`, `droidlogic.software.netflix`, `nrdp.modelgroup`, `reqGlEsVersion=0x30002`

## Pakete

| Paket | Version | Typ | Status | Kategorie |
|---|---|---|---|---|
| `android` | 14 | System / priv | aktiv | 4 – Betriebssystem |
| `android.autoinstalls.config.sei` | 1 | System | aktiv | 1 – Installiert Partner-Apps des Herstellers automatisch nach |
| `com.amazon.amazonvideo.livingroom` | 6.24.15+v16.0.1.422-allAbis | System | aktiv | 2 – Prime-Video-App |
| `com.android.adservices.api` | 14 | System / priv | aktiv | 3 – Werbe-Schnittstellen der Privacy Sandbox (Mainline-Modul) |
| `com.android.backupconfirm` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.bluetooth` | 14 | System / priv | aktiv | 4 – Bluetooth-Stack |
| `com.android.cameraextensions` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.captiveportallogin` | 14 | System | aktiv | 3 – Anmeldung in Hotel-/Gast-WLANs |
| `com.android.certinstaller` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.companiondevicemanager` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.connectivity.resources` | S-initial | System / priv | aktiv | 4 – Ressourcenpaket eines Systemmoduls |
| `com.android.cts.ctsshim` | 14-10093150 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.cts.priv.ctsshim` | 14-10093150 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.devicelockcontroller` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.dreams.basic` | 14 | System | aktiv | 2 – Einfacher Farbverlauf-Bildschirmschoner |
| `com.android.dynsystem` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.externalstorage` | 14 | System / priv | aktiv | 4 – Zugriff auf USB-Speicher und /sdcard für Apps |
| `com.android.federatedcompute.services` | T-initial | System | aktiv | 3 – Mainline-Modul |
| `com.android.health.connect.backuprestore` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.healthconnect.controller` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.hotspot2.osulogin` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.htmlviewer` | 14 | System | aktiv | 2 – Zeigt lokale HTML-Dateien (z. B. Lizenzen) an |
| `com.android.inputdevices` | 14 | System / priv | aktiv | 4 – Tastaturlayouts |
| `com.android.intentresolver` | 2021-11 | System / priv | aktiv | 4 – Dialog 'Öffnen mit …' |
| `com.android.keychain` | 14 | System | aktiv | 4 – Zertifikate und Schlüssel |
| `com.android.localtransport` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.location.fused` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.managedprovisioning` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.mtp` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.nearby.halfsheet` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.networkstack` | T-next | System / priv | aktiv | 4 – WLAN/LAN-Verbindungen |
| `com.android.networkstack.tethering` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.networkstack.tethering.droidlogic` | 1.0 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.ondevicepersonalization.services` | T-initial | System | aktiv | 3 – Mainline-Modul |
| `com.android.pacprocessor` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.printspooler` | 14 | System | aktiv | 1 – Android-Druckunterstützung |
| `com.android.providers.calendar` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.contacts` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.downloads` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.media` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.media.module` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.settings` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.tv` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.providers.userdictionary` | 14 | System / priv | aktiv | 4 – Systemdatenanbieter |
| `com.android.proxyhandler` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.rkpdapp` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.sdksandbox` | T-initial | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.se` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.settings.intelligence` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.sharedstoragebackup` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.shell` | 14 | System / priv | aktiv | 4 – ADB-Shell |
| `com.android.soundpicker` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.statementservice` | 1.0 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.systemui` | 14 | System / priv | aktiv | 4 – Benachrichtigungen, Dialoge, Lautstärkeanzeige |
| `com.android.tv.frameworkpackagestubs` | 1.0.1 | System | aktiv | 4 – Hält Rollen (Browser, Kontakte, Dokumente) für TV |
| `com.android.tv.overlay.framework` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Android TV |
| `com.android.tv.overlay.networkstack` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Android TV |
| `com.android.tv.overlay.settingsprovider` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Android TV |
| `com.android.tv.settings` | 1.0 | System / priv | aktiv | 4 – Systemeinstellungen und Notfall-Home |
| `com.android.tv.settings.gms.resoverlay` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay |
| `com.android.uwb.resources` | T-initial | System / priv | aktiv | 4 – Ressourcenpaket eines Systemmoduls |
| `com.android.vending` | 54.4.09-34 | System / priv | aktiv | 4 – App-Installation und Updates |
| `com.android.virtualmachine.res` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.vpndialogs` | 14 | System / priv | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.wallpaperbackup` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.wifi.dialog` | 14 | System | aktiv | 3 – AOSP-Systemkomponente |
| `com.android.wifi.resources` | R-initial | System / priv | aktiv | 4 – Ressourcenpaket eines Systemmoduls |
| `com.droidlogic` | 14 | System / priv | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.overlay` | 1.0 | System | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.tv.extras` | 1.0 | System / priv | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.tv.settings` | 1.0 | System / priv | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.tv.settings.resoverlay` | 1.0 | System | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.tvinput` | 1.0 | System | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.tvprovider.overlay` | 1.0 | System | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.droidlogic.updater` | 2025102802-fit34 | System | aktiv | 3 – Installiert Firmware-Updates |
| `com.droidlogic.wifitetheringoverlay` | 1.0 | System | aktiv | 4 – Amlogic-Hardwareschicht (HDMI, CEC, Video, Audio, Display) |
| `com.google.android.apps.mediashell` | 3.74.1015734857.04 | System / priv | aktiv | 2 – Streamen vom Handy auf die Box (Cast) |
| `com.google.android.backdrop` | 2.3.5 | System / priv | aktiv | 2 – Google-Bildschirmschoner mit Fotos/Kunst |
| `com.google.android.ext.services` | aml_ext_341816020 | System / priv | aktiv | 4 – Benachrichtigungs-Ranking, Autofill-Hilfe |
| `com.google.android.ext.shared` | 1 | System | aktiv | 3 – Google-Systemkomponente |
| `com.google.android.feedback` | 14-10342258 | System / priv | aktiv | 1 – Sendet Absturz- und Feedbackberichte an Google |
| `com.google.android.gms` | 26.48.32 | System / priv | aktiv | 4 – Konten, Cast-Grundlagen, Sicherheit, Standort, Updates |
| `com.google.android.gsf` | 14-10342258 | System / priv | aktiv | 4 – Basis der Google-Dienste |
| `com.google.android.inputmethod.latin` | 17.3.11.902587967-tv_release-armeabi-v7a | System | aktiv | 4 – Bildschirmtastatur |
| `com.google.android.katniss` | 7.55.87+1041829412.20 | System / priv | aktiv | 4 – Assistant-Taste, Sprachsuche, Voice-Interaction-Service |
| `com.google.android.marvin.talkback` | 14.2.0.740629310 | System / priv | aktiv | 2 – Screenreader (Bedienungshilfe) |
| `com.google.android.modulemetadata` | 2024-06-01 | System | aktiv | 3 – Google-Systemkomponente |
| `com.google.android.networkstack.tethering.google` | 1.0 | System | aktiv | 3 – Google-Systemkomponente |
| `com.google.android.onetimeinitializer` | 14-10342258 | System / priv | aktiv | 3 – Google-Systemkomponente |
| `com.google.android.overlay.googlewebview` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.overlay.gtvsconfig` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.overlay.modules.ext.services` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.overlay.modules.modulemetadata.forframework` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.overlay.modules.permissioncontroller` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.overlay.modules.permissioncontroller.forframework` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay für Systemmodule |
| `com.google.android.packageinstaller` | 14-13687712 | System / priv | aktiv | 4 – App-Installation |
| `com.google.android.partnersetup` | 100.448391512 | System / priv | aktiv | 3 – Herstellerspezifische Google-Konfiguration |
| `com.google.android.permissioncontroller` | aml_per_341810000 | System / priv | aktiv | 4 – Berechtigungsdialoge |
| `com.google.android.play.games` | 2026.12.72227 | System | aktiv | 1 – Spiele-Hub und Spielstände für Play-Spiele |
| `com.google.android.safetycenter.resources` | 33 | System / priv | aktiv | 4 – Ressourcenpaket eines Systemmoduls |
| `com.google.android.syncadapters.calendar` | 2023.18.3-530889391-release | System | aktiv | 2 – Synchronisiert Google-Kalender |
| `com.google.android.tts` | googletts.google-speech-apk_20261109.02_p0-tv.1017739697 | System / priv | aktiv | 4 – Sprachausgabe und Systemspracherkennung |
| `com.google.android.tungsten.setupwraith` | 1.0.1040347183 | System / priv | aktiv | 3 – Einrichtungsassistent; auf Google TV auch Home-Fallback |
| `com.google.android.tv.axel` | 0.27.437263842 | System / priv | aktiv | 3 – Fernbedienungs-Kopplung (A2DP-Status), Einrichtungsassistent, Einstellungs-Slices |
| `com.google.android.tv.dfuservice` | dfuservice_20260819_2358.1024337753 | System / priv | aktiv | 3 – Aktualisiert die Firmware von Bluetooth-Fernbedienungen |
| `com.google.android.tv.overlay.wifi.resources` | 1.0 | System | aktiv | 4 – Ressourcenpaket eines Systemmoduls |
| `com.google.android.tv.remote.service` | 7.00.999235495 | System / priv | aktiv | 4 – Handy-Fernbedienung, Sprachsuche über Fernbedienung |
| `com.google.android.tv.settings.energymodes.resoverlay` | 1.0 | System | aktiv | 4 – Ressourcen-Overlay |
| `com.google.android.tvlauncher` | 7.8.9-1024466822-f | System / priv | aktiv | 3 – Originaler Launcher, bleibt als Rückfallebene |
| `com.google.android.tvrecommendations` | 7.4.0-848496343-f | System / priv | aktiv | 4 – Systemrolle 'TV Notification Handler' |
| `com.google.android.tvsetup.partnercustomizer` | v1.0.0.2 | System / priv | aktiv | 3 – Einrichtungs- und Energiespar-Hooks des Herstellers |
| `com.google.android.webview` | 158.0.8127.92 | System | aktiv | 4 – Web-Inhalte in Apps (Anmeldungen, Hilfeseiten) |
| `com.google.android.youtube.tv` | 8.03.302 | System | aktiv | 2 – Offizielle YouTube-App |
| `com.google.android.youtube.tvmusic` | 1.12.07 | System | aktiv | 2 – YouTube-Music-App |
| `com.limelight` | 12.2 | Nutzer | aktiv | unbekannt (3) |
| `com.neilturner.aerialviews` | 1.9.1 | Nutzer | aktiv | 4 – Bildschirmschoner mit Luftaufnahmen |
| `com.nes.blerc` | v4.1.94.0 | System | aktiv | 4 – Kopplung und Sondertasten der Bluetooth-Fernbedienung |
| `com.nes.coreservice` | 1.0.6.41 | System | aktiv | 4 – LED, Audio-Umschaltung, Speicher, Boot-Aufgaben |
| `com.nes.daemon` | 20230512-fit31 | System | aktiv | 4 – Persistenter Hintergrunddienst des Herstellers |
| `com.nes.dvb.playtest` | V.1.0.5.0 | System / priv | aktiv | 3 – Hersteller-Komponente, als persistent gekennzeichnet |
| `com.nes.leanbacklauncher.partnercustomizer` | v1.0.0.2 | System | aktiv | 1 – Liefert Partner-Reihen, vorgegebene Apps und Werbeflächen an den Google-Launcher |
| `com.nes.recents` | 1.4.2-fit36-2026012001 | System | aktiv | 3 – Übersicht der zuletzt genutzten Apps (vermutlich langes Drücken von Home) |
| `com.nes.remoteota.one` | 2.1.32.00 | System | aktiv | 2 – Hersteller-OTA-Updates |
| `com.nes.remoteota.six` | 1.2.21.0 | System | aktiv | 2 – Hersteller-OTA-Updates |
| `com.nes.remoteota.two` | 1.0.88.0 | System | aktiv | 2 – Hersteller-OTA-Updates |
| `com.nes.seilivetv` | V.1.4.2.0 | System | deaktiviert | 2 – Live-TV-App des Herstellers |
| `com.nes.skywayclient` | 4.12.4-2026020601-fit35 | System / priv | aktiv | 2 – Hersteller-Cloud: Firmware-Prüfung, Datenschutzabfrage, Smart-Home, Mandanten-Code |
| `com.nes.tvglobalkeyhandler` | 1.0.202408230 | System | aktiv | 4 – Verarbeitet Netflix-/YouTube-/Prime-/Play-Tasten |
| `com.netflix.ninja` | 13.2.5 | System | aktiv | 2 – Netflix-App |
| `com.netflix.tokenmanager` | 14 | System | aktiv | 3 – Geräte-Identität (ESN) und DRM-Hilfe für Netflix |
| `com.standard.irtvcontrol` | 5.3.23.0 | System | aktiv | 3 – Lässt die Fernbedienung den Fernseher per IR steuern (Ein/Aus, Lautstärke, Eingang) |
| `com.utsmta.app` | v1.28 | System / priv | aktiv | 1 – Reagiert beim Booten und auf USB-Geräte; vermutlich Werks-/Produktionstest |
| `de.prosiebensat1digital.seventv` | 6.6.2-ATV-606245058 | Nutzer | aktiv | unbekannt (3) |
| `org.dtvkit.inputsource` | V.1.0.42.0 | System | aktiv | 3 – TV-Eingangsdienst |
| `org.jellyfin.androidtv` | 0.20.2 | Nutzer | aktiv | unbekannt (3) |
| `org.smarttube.stable` | 32.80 | Nutzer | aktiv | unbekannt (3) |
