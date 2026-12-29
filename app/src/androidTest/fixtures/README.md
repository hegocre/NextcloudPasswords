### Offline emulator test

Use an empty, disposable API 35 emulator. The fixture emulates only the Passwords endpoints used by this test. Never use an existing vault. The tests require the explicit `vaultFixture=isolated` argument, a debug package and emulator hardware. The test target stores a dummy loopback login and accepts a self-signed certificate. Discard the emulator after testing.

Install the debug and debugAndroidTest APKs. Use an emulator with no other network interfaces. In a separate terminal, start the HTTPS fixture from this directory. The server stores its single synthetic record in memory.

```sh
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=127.0.0.1 \
    -keyout "$tmp/priv" -out "$tmp/cert"
python3 offline_fixture.py "$tmp"
```

With a single emulator attached, run the following commands. Wait for the airplane mode state to settle before the first test.

```sh
adb -e reverse tcp:18443 tcp:18443
adb -e shell cmd connectivity airplane-mode enable
adb -e shell svc wifi disable
adb -e shell svc data disable
pkg=com.hegocre.nextcloudpasswords
run_fixture() {
    adb -e shell am instrument -w -e vaultFixture isolated \
        -e class "$pkg.data.password.OfflineDeviceTest#$1" \
        "$pkg.debug.test/androidx.test.runner.AndroidJUnitRunner"
}
run_fixture draft
adb -e shell am start -W -n "$pkg.debug/$pkg.ui.activities.MainActivity"
```

Check for **Offline Demo** and one pending edit after the cold start. Background the app, enable connectivity and wait for one create and the following list and find calls in the fixture log.

```sh
adb -e shell input keyevent HOME
adb -e shell cmd connectivity airplane-mode disable
adb -e shell svc wifi enable
adb -e shell svc data enable
# After the upload and follow-up fetch
run_fixture verify
adb -e reverse --remove tcp:18443
```

On a second clean offline emulator, run `run_fixture encryptedCache` instead of `draft`, then launch the app while still offline. Check for **Private Demo**. This case uses a randomly generated, encrypted keychain. It exercises local decryption only.
