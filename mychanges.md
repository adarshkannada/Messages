### dec 28 - v1.16
  - added swipe left/right navigation between Personal, Financial, Others, and Reminders tabs using `HorizontalPager`
  - synced bottom navigation bar taps with smooth pager animations and disabled wrapping at the first/last tabs
  - preserved per-tab scroll positions, filter chip state across config changes, and locked swiping during multi-select
  - deferred `Favourites`/`Groups` filter reset and reminders refresh until pager settles to prevent mid-drag flashes
### dec 27 - v1.15
  - fixed bill reminder detection for phrases like "pay bill by dec 29" and broader payment/reminder cues
  - added suffix amount parsing (`2000rs`, `2,000 rs.`, `1499.50 INR`, `999/-`) and prevented amounts from matching as years
  - added relative date support (`today`, `tonight`, `tomorrow`) with word-boundary intent/category matching and OTP exclusion
  - suppressed system Smart Actions ("Create reminder") on notifications when an app reminder or OTP is detected
  - added "Show OTP on lock screen" setting (on by default) with public `sms_keeper_otp` channel and brief screen wake on incoming OTPs
### dec 26 - v1.14
  - removed Fossify fake-version/sideloading dialog (`appLaunched` call) on app launch
  - replaced Fossify `AboutActivity` with a clean Material 3 Compose `AboutDialog` for `sms keeper`
  - removed `org.fossify.contacts` package queries/routing and FossifyOrg comment URL
### dec 26 - v1.13
  - expanded automatic reminders for credit card, broadband, mobile recharge, electricity, gas, water, DTH, insurance, and EMI SMS
  - added strict multi-format date parsing with 9:00 AM default time for date-only bills while preserving explicit travel/movie times
  - skipped already-paid confirmation SMS and deduplicated auto-reminders by `sms_id`
  - redesigned reminder cards with category icons, due-status chips, Auto badge, source SMS link, complete toggle, and delete action
  - linked reminders to exact source SMS in `ThreadActivity` with scroll and brief bubble highlight
  - refreshed reminders automatically when new SMS arrive or activity resumes
### dec 25 - v1.12
  - fixed stale category tab unread dots that stayed visible after reading messages
  - reset `unread_count` to 0 when marking a conversation read in Room
  - aligned category dots, Unread filter, and conversation badges on one unread check
### dec 25 - v1.11
  - show Contacts app profile pictures in conversation list and search results
  - async Glide loading with tonal colored avatar fallback (Person, Group, or MailOutline)
  - refresh contact photos on resume when READ_CONTACTS is granted
### dec 25 - v1.10
  - added Google Messages-style per-contact tonal avatar colors in conversation list and search results
  - deterministic color assignment per contact/thread identifier with high-contrast light and dark palettes
### dec 25 - v1.9
  - updated `README.md` for sms keeper
  - updated `AGENTS.md` changelog rules
  - added `scripts/build-signed-apk.ps1` for local signed builds
### dec 24 - v1.8
  - refactored OTP detection in `OtpHelper.kt` to use intent gate + candidate extraction + candidate scoring (fixes missed OTPs with intervening words like `JK-TPTBLJ-S`, decimal amounts like `Rs.123.19`, `G-123456` Google format, `Use X as your OTP`, `Enter X to verify`, multiline OTPs, and spaced/hyphenated 6–8 digit codes)
  - improved false-positive filtering (rejects currency amounts, card/account/order/ref/txn numbers, dates, URLs, and promo/coupon/referral/postal/zip codes)
### dec 23 - v1.7
  - clickable URL hyperlinks in chat threads (opens in default web browser, http/https only, with selection mode handling)
  - unread indicator dot across Personal, Financial, Others, and Reminders category tabs
  - select single, multiple, or all messages within a thread and delete selected (with Select All menu/action, checkboxes, and uncluttered selection bar)
  - call icon in thread header now opens the default Phone app dialpad with the number pre-filled (`ACTION_DIAL`)
  - View contact option added to thread 3-dot menu (opens contact in default Android Contacts app, with PhoneLookup fallback)
  - fixed `isSpecialNumber()` to check phone number instead of contact name (fixes missing phone subtitle, Call icon, and View contact for saved contacts)
  - app name updated to `sms keeper` in App Info and resources
  - new adaptive launcher icon (layered chat bubble with gradient background, round icon, and `evenOdd` monochrome stencil for Material You and third-party icon packs)
  - highlight OTP in incoming SMS notifications with one-tap `Copy <code>` action (sensitive clipboard flag, marks thread read, disables duplicate system smart-action chips)
  - fixed deleted conversations still appearing in search results (refresh search on `onResume` / `RefreshConversations`), fixed refresh race condition in `askConfirmDelete()`, and fixed confirmation dialog count (`1 conversation`)
### may 26 - v1.6
  - create auto/manual reminder from SMS
  - link sms to reminder
  - reminder section introduced
### may 26 - v1.5
  - minor defect fix
  
### may 26 - v1.4
  - migrate UI to jetpack compose
  - UI is now inspired by whatsapp
  - Each section has All, unread filters

### may 24
 - unlock full version features
 - app name change

### may 23
 - add feature to categorise SMS
   - Personal, Financial, Others categories
   - Menu moved to bottom with new icon
