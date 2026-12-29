# Local browser profiles

Android 11 or later with a secure screen lock is required. Select the app as Android's Autofill service and enable the external service in Brave or Chrome. Restart the browser when prompted. Open **Settings → Autofill → Addresses and payment cards** or choose the address or card suggestion on an eligible form.

Profiles belong to the Android user and app installation. They are separate from the Nextcloud account. Signing out of Nextcloud does not remove them. Delete profiles from the same settings screen before handing over a device. Clearing app data, removing the app or resetting the Android screen lock can make profiles unrecoverable.

- The vault is an atomic AES-GCM file in the no-backup directory. Its Android Keystore key requires recent strong biometric or device authentication. The app requests verification on entry and again when saving or deleting.
- The initial Android suggestion contains no stored profile values. The user sees the destination host and eligible field types, then chooses a profile. No security code is saved or offered.
- Browser signatures use the release entries in the passkey browser list. The service uses the latest AssistStructure and partitions visible, marked fields by HTTPS host, form, section, address type and payment category. Unknown, ambiguous and cross-origin frames may not receive suggestions.
- Use only synthetic profiles on a disposable emulator for testing. ProfileDeviceTest requires a newly unlocked, empty x86_64 emulator vault. It leaves demo entries for interactive checks. Discard the test instance afterwards.

## Form completion and changes

A single supported field can trigger the picker. In Brave and Chrome, explicit HTML autocomplete takes priority over conservative fallbacks (email/telephone input type, well-known contact field names and browser predictions). Cards require specific card hints. Native Android views require explicit Autofill hints and display the destination package instead of a website. WebViews outside the approved browsers are excluded. Check the destination and field list before selecting a profile.

One choice fills the matching fields of the section, including repeated email confirmation fields. Payment details and address sections have independent consent. Ambiguous repeated blocks fall back to individual fields. Hidden, password, security code, OTP and unsupported fields are out of scope.

Enable the existing **Save credentials** setting to allow profile review. When Android commits a supported form, the OS may offer to save it. A site or app must expose the fields and finish the autofill context. Forms with password fields retain the login save flow. The OS may ask before the app can compare against encrypted profiles. Confirming the OS prompt opens local review, and does not write the submitted data automatically.

The service rechecks the final structure, limits review to offered field IDs, and hands off a single-use, in-memory handle valid for at most 60 seconds. After verification the app suppresses matching subsets, offers a new profile or an explicit update and prepopulates the editor. Missing and empty fields preserve stored data. The user must check inferred name parts, expiry and address lines. Only a complete matching card number qualifies for a card update. Cancelling leaves the vault unchanged.
