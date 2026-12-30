# Dolby Atmos (AIDL)

Sony Xperia 1 VII (`pdx256`, `DAX3_3.7.0.8_r1`) AIDL Dolby Atmos stack with in-tree Material 3 Expressive `DolbyManager`.

## Device Integration

1. Inherit `dolby.mk` in your `device.mk` / `common.mk`:

```makefile
$(call inherit-product, vendor/dolby/dolby.mk)
```

2. Include `BoardConfigVendor.mk` in your `BoardConfig.mk` (keep `DEVICE_FRAMEWORK_COMPATIBILITY_MATRIX_FILE +=`):

```makefile
include vendor/dolby/BoardConfigVendor.mk
```

3. Include Dolby audio codecs in `media_codecs.xml`:

```xml
<Include href="media_codecs_dolby_audio.xml" />
```

4. In `audio_effects_config.xml`, add the `<library>` entries under `<libraries>` and the `<effect>` entries under `<effects>`.

```xml
<library name="dap" path="libswdapaidl.so"/>
<library name="dvl" path="libdlbvolaidl.so"/>
<library name="gamedap" path="libswgamedapaidl.so"/>

<effect name="dap" library="dap" uuid="9d4921da-8225-4f29-aefa-39537a04bcaa" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
<effect name="dlb_music_listener" library="dvl" uuid="40f66c8b-5aa5-4345-8919-53ec431aaa98" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
<effect name="dlb_ring_listener" library="dvl" uuid="21d14087-558a-4f21-94a9-5002dce64bce" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
<effect name="dlb_alarm_listener" library="dvl" uuid="6aff229c-30c6-4cc8-9957-dbfe5c1bd7f6" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
<effect name="dlb_notification_listener" library="dvl" uuid="1f0091e3-6ad8-40fe-9b09-5948f9a26e7e" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
<effect name="gamedap" library="gamedap" uuid="3783c334-d3a0-4d13-874f-0032e5fb80e2" type="fa81de0e-588b-11ed-9b6a-0242ac120002"/>
```

5. Attach `dlb_*_listener` to the relevant stream under `<postprocess>` in the same file. This lets Dolby Volume Leveler account for the volume of that stream. If such relevant streams already exist, add only the `<apply>` line to it and keep its existing effects.

```xml
<postprocess>
    <stream type="music">
        <apply effect="dlb_music_listener"/>
    </stream>
    <stream type="ring">
        <apply effect="dlb_ring_listener"/>
    </stream>
    <stream type="alarm">
        <apply effect="dlb_alarm_listener"/>
    </stream>
    <stream type="notification">
        <apply effect="dlb_notification_listener"/>
    </stream>
</postprocess>
```

6. Include [AudioFlinger: Update the Dolby DAP output handle on mix chain moves](https://github.com/Neoteric-OS/android_frameworks_av/commit/aca217874632e575d6bf97501f2990d0c709638d) in `frameworks/av`. Sony's DAP uses `EFFECT_PARAM_IO_HANDLE` (20) to follow the output mix when Android moves it between playback threads. If DAP stays on the previous output, it ignores media volume updates and Volume Leveler can make quiet playback too loud.
