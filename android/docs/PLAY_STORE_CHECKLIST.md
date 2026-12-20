# Play Store र गोपनीयता चेकलिस्ट

यो सूची release अघि एक-एक गरी जाँच्नका लागि हो। "पुष्टि भयो" लेखिएका कुरा बनेको APK बाट जाँचिएका हुन्। बाँकी तपाईंले Play Console वा फोनमा गर्नुपर्ने काम हुन्।

## अनुमति

बनेको debug र release APK भित्रको manifest मा यति मात्र अनुमति छन् (पुष्टि भयो):

| अनुमति | किन | कहिले मागिन्छ |
|---|---|---|
| `VIBRATE` | कि थिच्दा कम्पन | install हुँदा आफैँ, dialog बिना |
| `RECORD_AUDIO` | आवाजबाट टाइप | माइक पहिलो पटक थिच्दा |
| `<package>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX ले थप्ने, एपभित्रै सीमित | प्रयोगकर्ताले देख्दैनन् |

- [x] इन्टरनेट वा नेटवर्क अवस्थाको कुनै अनुमति छैन (पुष्टि भयो)।
- [x] APK भित्र OkHttp वा अनुवादको नेटवर्क कोड छैन (पुष्टि भयो)।
- [x] नेटवर्क अनुमति थपिएमा build रोकिन्छ: `verifyDebugOfflineManifest`, `verifyReleaseOfflineManifest`।
- [ ] Play Console को "App content" मा माइक्रोफोन अनुमतिको कारण लेख्ने: आवाजबाट टाइप।

## डाटा र backup

- [x] `android:allowBackup="false"` (पुष्टि भयो)।
- [x] सिकेका शब्द, सर्टकट र सेटिङ `noBackupFilesDir` मा बस्छन्।
- [x] एपले टाइप गरेको पाठ log मा लेख्दैन।
- [x] पासवर्ड, OTP, PIN, इमेल र URI फिल्डमा सुझाव, सिकाइ, आवाज र अनुवाद बन्द छन् (unit टेस्टले जाँच्छन्)।
- [ ] Data safety फारम भर्ने। एप आफैँले कुनै डाटा सङ्कलन वा साझा गर्दैन। **तर आवाजबाट टाइप गर्दा बोली फोनको आफ्नै बोली सेवामा जान्छ, र त्यो सेवाले इन्टरनेट प्रयोग गर्न सक्छ।** यो कुरा फारममा कसरी देखाउने भन्ने Play को निर्देशन हेरेर तपाईंले निर्णय गर्नुपर्छ।
- [ ] Privacy policy को URL राख्ने। माइक्रोफोन अनुमति भएकाले यो चाहिन्छ भनेर तयार गर्नुहोस्। त्यसमा लेख्ने कुरा: के फोनमै बस्छ, आवाज कसले पहिचान गर्छ, र डाटा कसरी मेटाउने।
- [ ] Store को विवरणमा "अफलाइन" लेख्दा आवाजबाट टाइपको कुरा छुट्याएर लेख्ने, ताकि दाबी र व्यवहार मिलोस्।

## अरू एपले खोल्न सक्ने कुरा

बनेको APK मा `exported="true"` भएका component (पुष्टि भयो):

- `MainActivity` — launcher को पहिलो स्क्रिन।
- `ShuddhaInputMethodService` — `BIND_INPUT_METHOD` अनुमतिले system ले मात्र जोड्न सक्छ।
- `androidx.profileinstaller.ProfileInstallReceiver` — AndroidX को, `DUMP` अनुमति चाहिन्छ।

सेटिङ स्क्रिन र माइक अनुमति स्क्रिन `exported="false"` छन्।

## Build र संस्करण

- [x] `targetSdk` 36, `minSdk` 26, compile Android 37.1 सँग।
- [x] R8 ले code र resource shrink गर्छ; release APK बन्छ (1.5 MB जति, signing बिना)।
- [x] Native library 16 KB page size अनुसार मिलेका छन् (पुष्टि भयो)।
- [x] एपमा अंग्रेजी र नेपाली पाठ मात्र छन्; library का अरू भाषा हटाइएका छन्।
- [ ] Play ले अहिले माग्ने न्यूनतम target API Play Console मा हेरेर `targetSdk` पुष्टि गर्ने।
- [ ] `applicationId` लाई Play को listing को package नामसँग मिलाउने। अहिले `com.shuddhatype.app` छ।
- [ ] `versionCode` लाई अघिल्लो upload भन्दा ठूलो राख्ने। अहिले 1 छ।
- [ ] Upload key ले sign गर्ने र Play App Signing खोल्ने।
- [x] `./gradlew :app:bundleRelease` ले AAB बनाउँछ (3.9 MB जति, signing बिना)।
- [ ] Sign गरिएको AAB बनाएर upload गर्ने।
- [ ] हरेक release सँग R8 को mapping फाइल upload गर्ने, ताकि crash report पढ्न मिलोस्।

## Android 15+ र स्क्रिन

- [x] सेटिङ र setup स्क्रिन edge-to-edge छन् र inset अनुसार padding राख्छन्।
- [x] किबोर्डले system bar र display cutout को inset ह्यान्डल गर्छ।
- [x] Predictive back खुला छ।
- [ ] माथिका तीनै कुरा Android 15 र 16 को फोनमा हेर्ने (कोडमा छन्, फोनमा जाँचिएका छैनन्)।

## Store listing

- [ ] एपको नाम, छोटो र लामो विवरण नेपाली र अंग्रेजी दुवैमा।
- [ ] किबोर्ड खोल्दा Android ले देखाउने चेतावनीबारे विवरणमा एक वाक्य: यो हरेक किबोर्डका लागि आउँछ, र शुद्ध टाइपसँग इन्टरनेट अनुमति छैन।
- [ ] फोनका screenshot: रोमन नेपाली, देवनागरी, सुझाव, अँध्यारो थिम, सेटिङ।
- [ ] Feature graphic र 512 px को icon।
- [ ] Content rating को प्रश्नावली, लक्षित उमेर समूह, र "विज्ञापन छैन" को घोषणा।
- [ ] सम्पर्क इमेल र privacy policy को link।

## Release अघिको अन्तिम जाँच

- [ ] `docs/IMPLEMENTATION_PLAN.md` को चरण 4 को सूची release build मा पूरा गर्ने।
- [ ] Internal testing track मा upload गरेर pre-launch report का crash र accessibility चेतावनी हेर्ने।
- [ ] कम्तीमा एउटा पुरानो (Android 8 वा 9) र एउटा नयाँ (Android 15 वा 16) फोनमा install गरेर टाइप गर्ने।
