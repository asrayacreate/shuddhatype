# शुद्ध टाइप — Android किबोर्ड

नेपाली (रोमन र देवनागरी) र अंग्रेजी लेख्ने किबोर्ड एप। एप पूर्ण रूपमा अफलाइन चल्छ: कुनै पनि manifest मा इन्टरनेट अनुमति छैन, र packaged manifest मा नेटवर्क अनुमति देखिएमा build नै रोकिन्छ।

## बनाउने तरिका

चाहिने कुरा: JDK 17 वा नयाँ, र Android SDK (platform 37.1 र build-tools 37.0.0)। SDK license स्वीकार भएको छ भने नभएको platform Gradle ले आफैँ डाउनलोड गर्छ।

Debug APK:

```bash
./gradlew :app:assembleDebug
```

सबै unit टेस्ट:

```bash
./gradlew test
```

Play Store का लागि release bundle (signing मिलाएपछि):

```bash
./gradlew :app:bundleRelease
```

`settings.gradle.kts` ले Maven Central को सट्टा Google को GCS mirror प्रयोग गर्छ। Android का artifact `google()` बाट आउँछन्।

## मोड्युलहरू

| मोड्युल | काम | टेस्ट |
|---|---|---|
| `core:common` | सेटिङको मोडेल, dispatcher, संवेदनशील पाठ चिन्ने नियम, पाठ नलेख्ने log | 3 |
| `core:transliteration` | रोमन नेपाली → देवनागरी, फोनेटिक key | 13 |
| `core:suggest` | शब्दकोश, सुझावको क्रम, फोनमै सिक्ने मोडेल, सर्टकट | 23 |
| `core:gesture` | ग्लाइड टाइपिङ डिकोडर | 5 |
| `core:translation` | अनुवादको cache र अफलाइन वाक्यांश (एपमा जोडिएको छैन) | 10 |
| `core:theme` | रङ, आकार, देवनागरी अनुकूल अक्षर मापन | 19 |
| `core:voice` | आवाजबाट टाइप, अवस्था मेसिन, गोपनीयता रोक | 48 |
| `data:storage` | सेटिङ, सिकेका शब्द र सर्टकटको स्थानीय भण्डारण | 64 |
| `core:ime` | किबोर्ड सेवा, लेआउट, टाइपिङ नियम, फिल्डको गोपनीयता नीति | 106 |
| `feature:settings` | सेटिङ स्क्रिन, सर्टकट व्यवस्थापन, डाटा रिसेट | 21 |
| `app` | सुरुको setup स्क्रिन, launcher icon, अन्तिम manifest | 13 |

जम्मा 325 unit टेस्ट। यी सबै JVM मा चल्छन्; फोन वा emulator मा चल्ने टेस्ट अझै छैन।

## डकुमेन्ट

- [आर्किटेक्चर](docs/ARCHITECTURE.md)
- [कार्यान्वयन र टेस्टिङ योजना](docs/IMPLEMENTATION_PLAN.md)
- [Play Store र गोपनीयता चेकलिस्ट](docs/PLAY_STORE_CHECKLIST.md)
