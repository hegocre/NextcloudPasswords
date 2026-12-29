### Password field history

Run `FieldHistoryTest` on the JVM and `FieldHistoryDeviceTest` on Android. The UI test uses in-memory examples. Real entry dialogs set the secure window flag.

For the optional network test use an empty disposable API 35 emulator with the debug app and Android test package installed. This test assumes emulator hardware, a debug package, a signed-out app and the explicit isolated fixture flag. It creates a dummy login for loopback only and allows a temporary self-signed certificate. Discard the emulator after the test.

Start the fixture from this directory in a separate terminal.

```sh
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=127.0.0.1 \
    -keyout "$tmp/priv" -out "$tmp/cert"
python3 history_fixture.py "$tmp"
```

With a single emulator attached, run the following.

```sh
adb -e reverse tcp:18443 tcp:18443
pkg=com.hegocre.nextcloudpasswords
adb -e shell am instrument -w -e vaultFixture isolated \
    -e class "$pkg.data.password.RevisionApiDeviceTest" \
    "$pkg.debug.test/androidx.test.runner.AndroidJUnitRunner"
adb -e reverse --remove tcp:18443
```

The test requests revisions, restores a previous username and reads the new revision. The test server rejects a second update with a stale revision. Restart the fixture before rerunning.
