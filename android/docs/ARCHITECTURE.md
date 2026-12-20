# आर्किटेक्चर

## मुख्य सिद्धान्त

- **सबै कुरा फोनभित्रै।** सर्भर छैन, खाता छैन, sync छैन। एपसँग इन्टरनेट अनुमति छैन।
- **नियम र स्क्रिन छुट्टै।** टाइपिङका नियम, गोपनीयता नीति, लेआउट र सुझाव शुद्ध Kotlin मा छन् र JVM मा टेस्ट हुन्छन्। Android का view र service ले ती नियम बोलाउने मात्र गर्छन्।
- **निर्भरता एकै दिशामा।** `app` → `feature:settings` र `core:ime` → अन्य `core` मोड्युल र `data:storage` → `core:common`। तल्लो मोड्युलले माथिल्लोलाई चिन्दैन।
- **टाइप गर्दा मुख्य thread खाली।** शब्दकोश खोज्ने, फाइल लेख्ने र सुझाव बनाउने काम पृष्ठभूमिमा हुन्छ।
- **गोपनीयता एकै ठाउँमा निर्णय हुन्छ।** हरेक फिल्डका लागि एउटा `FieldPolicy` बन्छ, र सुझाव, सिकाइ, आवाज, अनुवाद सबैले त्यही हेर्छन्।

## मोड्युलहरू

### शुद्ध Kotlin (Android नचाहिने)

- **`core:common`** — `KeyboardSettings` (सबै सेटिङको अपरिवर्तनीय मोडेल), `InputLanguage`, `DispatcherProvider`, `TextClassifier` (इमेल, लिंक, OTP जस्ता पाठ चिन्ने) र `SafeLog` (टाइप गरेको पाठ कहिल्यै log नगर्ने)।
- **`core:transliteration`** — `RomanToDevanagari` ले "namaste" लाई नमस्ते बनाउँछ। `PhoneticKey` ले "ramro" र "raamro" जस्ता फरक हिज्जेलाई एउटै शब्दसँग मिलाउँछ।
- **`core:suggest`** — `DefaultSuggestionEngine` ले शब्दकोश, प्रयोगकर्ताको आफ्नै मोडेल र सर्टकट मिलाएर सुझाव दिन्छ। `PersonalModel` ले शब्द, शब्द जोडी र रोमन हिज्जेको रोजाइ सिक्छ। `LearningFilter` ले इमेल, लिंक, OTP, 4 वा बढी अंक र एक अक्षरका शब्द सिक्न दिँदैन।
- **`core:gesture`** — `GlideDecoder` ले औंलाको बाटोलाई कि का केन्द्रसँग दाँजेर शब्द अनुमान गर्छ।
- **`core:translation`** — cache, अफलाइन वाक्यांश सूची र provider fallback भएको अनुवाद तह। **यो मोड्युल एपमा जोडिएको छैन**, त्यसैले APK मा कुनै नेटवर्क कोड छैन।

### Android

- **`core:theme`** — उज्यालो, अँध्यारो र उच्च कन्ट्रास्ट रङ। `KeyboardMetricsCalculator` ले स्क्रिन, घनत्व र प्रयोगकर्ताको उचाइ सेटिङबाट pixel आकार निकाल्छ। देवनागरीका माथि र तलका मात्रा नकाटिऊन् भनेर लाइन उचाइ ठूलो राखिएको छ।
- **`core:voice`** — `VoiceInputController` ले फोनको आफ्नै `SpeechRecognizer` प्रयोग गर्छ। `VoicePrivacyGuard` ले पासवर्ड, OTP र PIN फिल्डमा माइक रोक्छ। एपले आवाज राख्दैन।
- **`data:storage`** — `ShuddhaStorage` ले तीनवटा JSON फाइल सम्हाल्छ: `settings.json`, `personal_model.json`, `shortcuts.json`। फाइलहरू `noBackupFilesDir/shuddhatype` मा बस्छन्।
- **`core:ime`** — `ShuddhaInputMethodService`, लेआउट (`Layouts`, `KeyFrames`), टाइपिङ नियम (`KeyboardController`), फिल्ड नीति (`FieldPolicyEvaluator`) र view हरू (`KeyboardView`, `SuggestionStripView`, `KeyboardRootView`)।
- **`feature:settings`** — Compose मा बनेको सेटिङ स्क्रिन। नियम `SettingsRules` मा र काम `SettingsController` मा छन्।
- **`app`** — सुरुको setup स्क्रिन, launcher icon, र packaged manifest जाँच्ने build task।

## एउटा कि थिच्दा के हुन्छ

1. `KeyboardView` ले औंलाको स्थानबाट कि चिन्छ र `KeyboardController.onKey` बोलाउँछ।
2. Controller ले composing पाठ अद्यावधिक गर्छ र `EditorBridge` मार्फत एपको text field मा लेख्छ।
3. Controller ले `SuggestionRequest` बनाउँछ। Service ले त्यसलाई पृष्ठभूमि dispatcher मा पठाउँछ।
4. `DefaultSuggestionEngine` ले शब्दकोश, सिकेका शब्द र सर्टकटबाट सुझाव बनाउँछ।
5. जवाफ मुख्य thread मा फर्कन्छ। पुरानो अनुरोधको ढिलो जवाफ बेवास्ता हुन्छ।
6. शब्द पक्का भएपछि मात्र `LearningRecorder` ले सिकाइलाई फाइलमा लेख्छ। पछिल्लो कि ले त्यो शब्द इमेल वा लिंकको भाग रहेछ भन्ने देखाए सिकाइ रद्द हुन्छ।

## थ्रेडिङ

- Service सँग एउटै `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)` छ, र `onDestroy` मा रद्द हुन्छ।
- सुझावका अनुरोध `MutableSharedFlow` (`DROP_OLDEST`) र `collectLatest` बाट जान्छन्। छिटो टाइप गर्दा पुरानो गणना आफैँ रद्द हुन्छ।
- शब्दकोश, सिकेको मोडेल र सेटिङ IO dispatcher मा पढिन्छन्। सेटिङ नपढिएसम्म किबोर्ड निजी मोडमा जस्तै चल्छ (केही सिक्दैन)।
- ग्लाइडको डिकोडर पृष्ठभूमिमा बन्छ। ग्लाइड सकिँदा डिकोड मुख्य thread मै हुन्छ; यसको समय वास्तविक फोनमा नाप्न बाँकी छ।
- सेटिङ स्क्रिनका लेखाइ `viewModelScope` मा हुन्छन्, त्यसैले स्क्रिन घुम्दा अधुरो रहँदैनन्।

## जीवनचक्र र मेमोरी

- `InputConnection` कहिल्यै field मा राखिँदैन। `InputConnectionEditor` ले हरेक पटक service बाट ताजा माग्छ।
- View का timer (`KeyboardView` को long-press र दोहोरिने backspace) `onDetachedFromWindow` मा हट्छन्।
- `ShuddhaStorage` एउटै singleton हो र application context मात्र समात्छ।
- सेटिङ स्क्रिनले डाटा सफा गर्दा चलिरहेको किबोर्डको मेमोरीमा भएको मोडेल पनि खाली हुन्छ (`clearedAtMillis` flow बाट)।

## फिल्डअनुसार गोपनीयता नीति

`FieldPolicyEvaluator.evaluate` ले `EditorInfo` को `inputType`, `imeOptions` र hint हेरेर निर्णय गर्छ।

| फिल्ड | सुझाव | सिकाइ | आवाज | अनुवाद | सेभ गरेको सर्टकट छान्न |
|---|---|---|---|---|---|
| सामान्य पाठ | हुन्छ | हुन्छ | हुन्छ | सेटिङअनुसार | हुन्छ |
| पासवर्ड (text, visible, web) | हुँदैन | हुँदैन | हुँदैन | हुँदैन | हुँदैन |
| अंकको पासवर्ड / PIN | हुँदैन | हुँदैन | हुँदैन | हुँदैन | हुँदैन |
| hint मा OTP, PIN जस्ता शब्द | हुँदैन | हुँदैन | हुँदैन | हुँदैन | हुँदैन |
| अंक, फोन, मिति | हुँदैन | हुँदैन | हुँदैन | हुँदैन | हुन्छ |
| इमेल, URI | हुँदैन | हुँदैन | हुँदैन | हुँदैन | हुन्छ |
| निजी मोड वा `NO_PERSONALIZED_LEARNING` | हुन्छ | हुँदैन | हुँदैन | हुँदैन | हुन्छ |
| `NO_SUGGESTIONS` flag | हुँदैन | हुँदैन | हुन्छ | सेटिङअनुसार | हुन्छ |

थप नियम:

- पासवर्ड फिल्डमा थिचेको अक्षरको pop-up देखिँदैन र माइकको बटन लुक्छ।
- सेटिङ नपढिएसम्म किबोर्डले केही सिक्दैन। कुनै फिल्डमा focus नआएसम्म केही सुझाउँदैन र सिक्दैन।
- `SafeLog` ले टाइप गरेको पाठ log मा लेख्दैन।

## भण्डारण

- **कहाँ:** एपको निजी `noBackupFilesDir`। `allowBackup="false"` र data extraction नियमले cloud backup र फोनबाट फोनमा सार्ने दुवै रोक्छन्।
- **सीमा:** 5,000 शब्द, 15,000 शब्द जोडी, 5,000 रोमन रोजाइ, 500 सर्टकट। पुराना र कम प्रयोग भएका प्रविष्टि आफैँ हट्छन् (30 दिनको half-life)।
- **नलेखिने कुरा:** सिकाइमा इमेल, लिंक, OTP, 4 वा बढी अंक। सर्टकटमा `pw`, `otp`, `pin`, `password` जस्ता नाम र "password: ..." जस्तो लेबल भएको पाठ।
- **लेखिन मिल्ने कुरा:** प्रयोगकर्ताले आफैँ बनाएको सर्टकटमा इमेल, फोन नम्बर, ठेगाना, मिति, पोस्टल कोड।
- **सफा गर्ने:** `clearLearnedData()` (सिकेका शब्द मात्र) र `resetEverything()` (शब्द, सर्टकट र सेटिङ)।

## Android 15+ र edge-to-edge

- किबोर्डको window ले API 30+ मा system bar पछाडि कोर्छ। `KeyboardRootView` ले system bar र display cutout को inset अनुसार तल र छेउमा padding थप्छ।
- सेटिङ र setup स्क्रिनले `enableEdgeToEdge()` प्रयोग गर्छन् र `WindowInsets.safeDrawing` अनुसार आफैँ padding राख्छन्।
- Predictive back खुला छ (`enableOnBackInvokedCallback`)।
- APK भित्रका native library (AndroidX का) 16 KB page size अनुसार मिलेका छन्।

## नबनेका वा आंशिक कुरा

- **अनुवाद:** किबोर्डमा बटन छ तर "पछि आउँछ" भन्ने सूचना मात्र देखाउँछ। अफलाइन वाक्यांश सूची किबोर्डसँग जोडिएको छैन।
- **शब्दकोश:** 514 नेपाली र 372 अंग्रेजी शब्दको हातले बनाएको सुरुवाती सूची मात्र छ।
- **इमोजी प्यानल, clipboard, एक हाते मोड:** बनेका छैनन्।
- **फोनमा जाँच:** view, inset, आवाज, ह्याप्टिक र IME जीवनचक्र compile भएका छन् तर कुनै फोन वा emulator मा चलाइएका छैनन्।
