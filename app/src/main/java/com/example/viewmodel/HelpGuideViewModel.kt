package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "HelpGuideViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class HelpLanguagePreset(
    val code: String,
    val displayName: String,
    val bcp47Locale: String
)

data class HelpChapter(
    val id: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val meaningTip: String
) {
    fun fullSpokenText(): String = buildString {
        append(title)
        append(". ")
        append(summary)
        append(" ")
        steps.forEach { step ->
            append(step)
            append(" ")
        }
        if (meaningTip.isNotBlank()) {
            append(meaningTip)
        }
    }
}

sealed interface HelpTranslationState {
    data class Ready(
        val languageName: String,
        val bcp47Locale: String,
        val chapters: List<HelpChapter>
    ) : HelpTranslationState

    data class Loading(val targetLanguage: String) : HelpTranslationState
    data class Error(val targetLanguage: String, val message: String) : HelpTranslationState
}

object HelpGuideDefaults {
    val presets: List<HelpLanguagePreset> = listOf(
        HelpLanguagePreset("hi", "हिन्दी", "hi-IN"),
        HelpLanguagePreset("en", "English", "en-IN"),
        HelpLanguagePreset("mr", "मराठी", "mr-IN"),
        HelpLanguagePreset("gu", "ગુજરાતી", "gu-IN"),
        HelpLanguagePreset("bn", "বাংলা", "bn-IN"),
        HelpLanguagePreset("ta", "தமிழ்", "ta-IN"),
        HelpLanguagePreset("te", "తెలుగు", "te-IN"),
        HelpLanguagePreset("kn", "ಕನ್ನಡ", "kn-IN"),
        HelpLanguagePreset("ml", "മലയാളം", "ml-IN"),
        HelpLanguagePreset("pa", "ਪੰਜਾਬੀ", "pa-IN"),
        HelpLanguagePreset("ur", "اردو", "ur-PK"),
        HelpLanguagePreset("es", "Español", "es-ES"),
        HelpLanguagePreset("fr", "Français", "fr-FR"),
        HelpLanguagePreset("ar", "العربية", "ar-SA")
    )

    val englishChapters: List<HelpChapter> = listOf(
        HelpChapter(
            id = "overview",
            title = "1. Home Screen & Transactions Tab (Daily, Calendar, Monthly)",
            summary = "The Transactions tab is your daily money diary. At the top you always see three totals: Income in Blue, Expense in Red, and Total Balance.",
            steps = listOf(
                "Daily View: Shows every transaction grouped day by day with the date, day of week, category, account name, and amount.",
                "Calendar View: Displays a full monthly calendar with daily blue income and red expense numbers under each date. Tap any date to inspect or add an entry for that day.",
                "Monthly View: Shows month-by-month income, spending, and net savings across the entire year so you can compare months easily.",
                "Summary View: Gives a quick snapshot of your budgets, upcoming recurring bills, and savings rate.",
                "Top Icons: Use the Search icon to filter entries by word, amount, account, or category, and use the Bookmark icon for 1-tap frequent entries."
            ),
            meaningTip = "Simple meaning: Blue means money coming IN (Income), Red means money going OUT (Expense), and Grey means moving money between your own accounts (Transfer)."
        ),
        HelpChapter(
            id = "add_entry",
            title = "2. Adding Income, Expense & Transfer (+ Button)",
            summary = "Tap the round + button at the bottom-right corner anytime to record a new transaction in seconds.",
            steps = listOf(
                "Choose Entry Type at the top: Income (Salary, Bonus, Cashback), Expense (Food, Travel, Bills), or Transfer (moving money from Bank to Cash or Wallet).",
                "Enter Amount using the built-in Calculator Keypad: You can type directly or tap the calculator icon to use +, -, ×, and ÷ before saving.",
                "Select Date & Time: Tap the date or time to backdate an old bill, or tap Rep/Inst. to make it repeat automatically every day, week, month, or year.",
                "Pick Category & Account: Select which category the money belongs to and which account paid or received it.",
                "Add Note, Tag & Receipt Photo: Write a short note, add a #Tag (like Office or Trip), or tap the camera icon to attach a bill photo from your gallery."
            ),
            meaningTip = "Automatic Double-Entry Magic: Expense automatically reduces your account balance, Income increases it, and Transfer moves money from From-Account to To-Account without changing your total Income or Expense."
        ),
        HelpChapter(
            id = "categories",
            title = "3. Categories & Subcategories (Add, Edit & Organize)",
            summary = "Categories group your spending (like Food or Transport), and Subcategories break each category into finer details (like Lunch, Groceries, Dinner).",
            steps = listOf(
                "When tapping Category on the New Entry screen, Main Categories appear on the left side and their Subcategories appear on the right side.",
                "Tap any Main Category on the left to view its Subcategories on the right, then tap a Subcategory to select it immediately.",
                "Need a new Subcategory right away? Tap '+ Add Subcategory' at the bottom of the right pane.",
                "Want to rename, change icon/color, or delete categories? Tap the Pencil (Edit) icon on the Category bar, or go to More → Configuration → Income/Expenses Category Setting."
            ),
            meaningTip = "Tip: If you prefer simple categories without subcategories, you can turn Subcategory OFF anytime in More → Configuration → Subcategory."
        ),
        HelpChapter(
            id = "accounts_groups",
            title = "4. Accounts Tab & All 7 Account Groups",
            summary = "The Accounts tab tracks every rupee you own and owe across 7 organized groups: Cash, Bank Accounts, Saving Accounts, Cards, Investments, Loans, and Other.",
            steps = listOf(
                "Top Summary Strip: Assets (Blue) shows total money you own, Liabilities (Red) shows credit card dues or loans you owe, and Total shows your true Net Worth (Assets minus Liabilities).",
                "Unlimited Accounts: You can create as many accounts as you want inside Saving Account, Bank, Investments (SIP, FD, Mutual Funds), Loan, Card, Cash, or Other.",
                "Three Dots (⋮) Menu at top-right: Tap ⋮ to Add a new account, Edit/Modify account names or starting balances, Show/Hide accounts from the list, Delete accounts, or Modify Orders to rearrange them."
            ),
            meaningTip = "Deleted an account by mistake? Go to More → Accounts → Deleted accounts and tap Restore to bring it back safely."
        ),
        HelpChapter(
            id = "account_statement",
            title = "5. Account Statement & Report (Deposit, Withdrawal, Balance)",
            summary = "Tap any account in the Accounts tab to open its complete passbook-style Statement and visual Report.",
            steps = listOf(
                "Switch between Daily, Monthly, and Annually tabs at the top to view activity for any time period.",
                "Header Strip: Deposit (Blue) = total money added into this account, Withdrawal (Red) = total money spent or transferred out, Total = net change (Deposit minus Withdrawal), and Balance = current running balance of this account.",
                "Tap the Report tab or chart icon to see bar charts comparing monthly deposits, withdrawals, and balance growth for that specific account.",
                "Use the + button inside the account screen to quickly log a new entry pre-filled with that account."
            ),
            meaningTip = "Simple meaning: Deposit is money entering that account, Withdrawal is money leaving it, and Balance is the exact money left inside that account right now."
        ),
        HelpChapter(
            id = "stats_drilldown",
            title = "6. Stats Tab & Category-to-Subcategory Report",
            summary = "The Stats tab turns your entries into clear charts so you instantly know where your money is going.",
            steps = listOf(
                "Switch between Income and Expense tabs at the top, and toggle Monthly or Annual view.",
                "The Donut/Pie Chart and ranked Category List show the percentage and exact ₹ amount spent on each category.",
                "Tap any Category row in the list to open its Subcategory Drill-Down Report: you will see Total Balance for that category, an 8-month spending trend line chart, Subcategory percentage rows, and date-wise entries.",
                "Tap any Subcategory row inside the drill-down to filter the trend line and transaction list down to that exact subcategory."
            ),
            meaningTip = "Use this report at the end of every month to spot which subcategory (like Eating Out or Online Shopping) grew the most."
        ),
        HelpChapter(
            id = "budgets_repeat",
            title = "7. Budgets, Repeat Rules & Bookmarks",
            summary = "Control overspending and save time on routine bills with Monthly Budgets, Repeat schedules, and 1-Tap Bookmarks.",
            steps = listOf(
                "Budgets: Open Accounts → Budget tab (or More → Configuration → Budget Setting) to set a monthly ₹ limit per category. The progress bar turns Amber at 80% warning and Red if exceeded.",
                "Repeat Setting: Mark Rent, EMI, Salary, or SIP with Repeat while adding an entry, then manage or post them anytime from More → Configuration → Repeat Setting.",
                "Bookmarks: Tap the Star icon on the New Entry screen to save frequent purchases (like Daily Milk or Metro Card) so you can log them in one tap from More → Bookmarks."
            ),
            meaningTip = "Setting a budget does not block transactions—it gives you an early visual warning before you overspend."
        ),
        HelpChapter(
            id = "more_security",
            title = "8. More Settings, CalcBox, Backup & PIN Security",
            summary = "Customize RupeeLedger to fit your exact habit and keep your financial records private and backed up.",
            steps = listOf(
                "Configuration: Customize Main/Sub Currency, Start Screen (Daily/Calendar), Monthly Start Date, Weekly Start Day, Tag Settings, Input Order, App Style (Light/Dark/System), and Language.",
                "CalcBox: Open More → CalcBox anytime for a quick standalone calculator.",
                "Backup & Export: Open More → Backup to download an Excel/CSV spreadsheet of all entries, save a full JSON backup file, or restore data from a saved JSON backup.",
                "Passcode Lock: Tap Passcode in More to enable a 4-Digit PIN lock so nobody else can open your ledger without your PIN."
            ),
            meaningTip = "Cloud Sync: Your ledger automatically syncs securely to your signed-in Google account, so your records stay safe even if you switch phones."
        )
    )

    val hindiChapters: List<HelpChapter> = listOf(
        HelpChapter(
            id = "overview",
            title = "1. होम स्क्रीन और Transactions टैब (दैनिक, कैलेंडर और मासिक हिसाब)",
            summary = "Transactions टैब आपकी रोज़ाना की पैसों की डायरी है। सबसे ऊपर आपको हमेशा तीन कुल आँकड़े दिखते हैं: नीले रंग में आमदनी (Income), लाल रंग में खर्च (Expense) और कुल बैलेंस (Total)।",
            steps = listOf(
                "Daily (दैनिक) व्यू: इसमें हर तारीख़ के हिसाब से आपकी सभी एंट्रीज़, कैटेगरी, अकाउंट का नाम और रकम साफ़-साफ़ दिखाई देती है।",
                "Calendar (कैलेंडर) व्यू: पूरे महीने का कैलेंडर दिखता है, जिसमें हर तारीख़ के नीचे उस दिन की नीली आमदनी और लाल खर्च लिखा होता है। किसी भी तारीख़ पर क्लिक करके उस दिन का हिसाब देख या जोड़ सकते हैं।",
                "Monthly (मासिक) व्यू: पूरे साल के हर महीने की आमदनी, खर्च और बचत एक साथ तुलना करके देख सकते हैं।",
                "Summary (सारांश) व्यू: इसमें आपके बजट, आने वाले रिपीट बिल और बचत का पूरा सार एक नज़र में मिलता है।",
                "ऊपर दिए आइकन: Search (खोज) आइकन से किसी भी शब्द, रकम या कैटेगरी से एंट्री खोजें, और Bookmark आइकन से रोज़ के फिक्स खर्च एक क्लिक में जोड़ें।"
            ),
            meaningTip = "आसान मतलब: नीला रंग = पैसा आया (Income), लाल रंग = पैसा खर्च हुआ (Expense), और ग्रे रंग = अपने ही एक अकाउंट से दूसरे अकाउंट में पैसा भेजना (Transfer)।"
        ),
        HelpChapter(
            id = "add_entry",
            title = "2. नई आमदनी, खर्च या ट्रांसफर कैसे जोड़ें (+ बटन)",
            summary = "नीचे दाईं तरफ़ दिए गए गोल '+' बटन पर क्लिक करके आप कुछ ही सेकंड में कोई भी एंट्री लिख सकते हैं।",
            steps = listOf(
                "सबसे ऊपर टाइप चुनें: Income (सैलरी, कमाई), Expense (खाना, किराया, शॉपिंग) या Transfer (बैंक से कैश निकालना या एक अकाउंट से दूसरे में भेजना)।",
                "कैलकुलेटर कीपैड से Amount डालें: आप सीधे रकम लिख सकते हैं या कैलकुलेटर आइकन दबाकर +, -, ×, ÷ से जोड़-घटाव करके सही रकम सेव कर सकते हैं।",
                "तारीख़ और समय चुनें: पुरानी तारीख़ का बिल जोड़ने के लिए तारीख़ पर क्लिक करें। अगर यह खर्च हर महीने होता है (जैसे किराया या EMI), तो Rep/Inst. पर क्लिक करके Repeat सेट करें।",
                "Category और Account चुनें: पैसा किस चीज़ पर खर्च हुआ (कैटेगरी) और किस अकाउंट (कैश, बैंक या कार्ड) से गया, यह चुनें।",
                "Note, Tag और बिल की फोटो: नोट में छोटी जानकारी लिखें, + Tag से #Office या #Trip जैसा टैग लगाएँ, और कैमरा आइकन से बिल या रसीद की फोटो सेव करें।"
            ),
            meaningTip = "ऑटोमैटिक बैलेंस सिस्टम: खर्च जोड़ते ही चुने हुए अकाउंट से पैसा अपने-आप घट जाता है, आमदनी जोड़ने पर बढ़ जाता है, और ट्रांसफर करने पर एक अकाउंट से घटकर दूसरे में जुड़ जाता है।"
        ),
        HelpChapter(
            id = "categories",
            title = "3. कैटेगरी और सबकैटेगरी कैसे बनाएँ और एडिट करें",
            summary = "कैटेगरी मुख्य समूह है (जैसे Food या Travel) और सबकैटेगरी उसके अंदर की छोटी श्रेणी है (जैसे Lunch, Dinner, किराना, ऑटो)।",
            steps = listOf(
                "नई एंट्री जोड़ते समय जब आप Category पर क्लिक करते हैं, तो बाईं ओर मुख्य कैटेगरी और दाईं ओर उसकी सबकैटेगरी खुलती हैं।",
                "बाईं ओर किसी भी कैटेगरी पर क्लिक करें और दाईं ओर से उसकी सबकैटेगरी चुन लें।",
                "तुरंत नई सबकैटेगरी बनाने के लिए दाईं ओर नीचे दिए '+ Add Subcategory' बटन पर क्लिक करें।",
                "किसी भी कैटेगरी का नाम, आइकन या रंग बदलने अथवा डिलीट करने के लिए ऊपर पेंसिल (Edit) आइकन दबाएँ, या More → Configuration → Income/Expenses Category Setting में जाएँ।"
            ),
            meaningTip = "ज़रूरी बात: अगर आपको सबकैटेगरी नहीं चाहिए, तो More → Configuration में जाकर 'Subcategory' को OFF भी कर सकते हैं।"
        ),
        HelpChapter(
            id = "accounts_groups",
            title = "4. Accounts टैब और सभी 7 अकाउंट ग्रुप का मतलब",
            summary = "Accounts टैब में आपके सभी पैसे और उधार 7 आसान ग्रुप में बँटे रहते हैं: Cash, Bank Accounts, Saving Accounts, Cards, Investments, Loans और Other।",
            steps = listOf(
                "सबसे ऊपर का सार: Assets (नीला) = आपके पास कुल कितना पैसा है, Liabilities (लाल) = आपके ऊपर कितना लोन या क्रेडिट कार्ड बकाया है, और Total = आपकी असली नेट-वर्थ (Assets में से Liabilities घटाकर)।",
                "अनगिनत अकाउंट बनाएँ: आप Saving Account, Bank, Investments (SIP, FD, शेयर), Loan, Card, Cash या Other ग्रुप में जितने चाहें उतने अकाउंट बना सकते हैं।",
                "ऊपर दाईं ओर तीन डॉट्स (⋮) मेन्यू: यहाँ से आप नया अकाउंट जोड़ सकते हैं (Add), नाम या बैलेंस बदल सकते हैं (Edit/Modify), किसी अकाउंट को छुपा या दिखा सकते हैं (Show/Hide), डिलीट कर सकते हैं (Delete), या ऊपर-नीचे क्रम बदल सकते हैं (Modify Orders)।"
            ),
            meaningTip = "अगर कोई अकाउंट गलती से डिलीट हो जाए, तो More → Accounts → Deleted accounts में जाकर एक क्लिक में Restore (वापस) कर सकते हैं।"
        ),
        HelpChapter(
            id = "account_statement",
            title = "5. अकाउंट स्टेटमेंट और रिपोर्ट (Deposit, Withdrawal, Balance)",
            summary = "Accounts टैब में किसी भी अकाउंट के नाम पर क्लिक करने से उसकी पूरी बैंक पासबुक जैसी स्टेटमेंट और रिपोर्ट खुल जाती है।",
            steps = listOf(
                "ऊपर दिए Daily, Monthly और Annually टैब से दिन, महीने या पूरे साल का हिसाब अलग-अलग देख सकते हैं।",
                "ऊपर लिखे शब्दों का मतलब: Deposit (नीला) = इस अकाउंट में कुल कितना पैसा जमा हुआ, Withdrawal (लाल) = इस अकाउंट से कुल कितना पैसा निकला या खर्च हुआ, Total = जमा और निकासी का अंतर, और Balance = इस समय अकाउंट में मौजूद सही बैलेंस।",
                "Report टैब या चार्ट आइकन पर क्लिक करके आप ग्राफ़ के रूप में देख सकते हैं कि किस महीने कितना जमा और खर्च हुआ।",
                "अकाउंट के अंदर दिए '+' बटन से सीधे उसी अकाउंट की नई एंट्री तुरंत लिख सकते हैं।"
            ),
            meaningTip = "आसान मतलब: Deposit = पैसा जमा होना, Withdrawal = पैसा निकलना, और Balance = अभी अकाउंट में बचा हुआ कुल पैसा।"
        ),
        HelpChapter(
            id = "stats_drilldown",
            title = "6. Stats टैब और कैटेगरी से सबकैटेगरी रिपोर्ट",
            summary = "Stats टैब आपके सारे खर्च और आमदनी को सुंदर चार्ट में दिखाता है ताकि आप समझ सकें कि पैसा सबसे ज़्यादा कहाँ जा रहा है।",
            steps = listOf(
                "सबसे ऊपर Income या Expense चुनें और Monthly या Annual अवधि तय करें।",
                "गोल चार्ट और नीचे दी गई लिस्ट में हर कैटेगरी का प्रतिशत (%) और सही ₹ रकम दिखती है।",
                "किसी भी कैटेगरी पर क्लिक करते ही उसकी Subcategory रिपोर्ट खुल जाती है — इसमें उस कैटेगरी का कुल बैलेंस, पिछले 8 महीनों के खर्च का ट्रेंड ग्राफ़ और सबकैटेगरी का ब्यौरा दिखता है।",
                "अंदर किसी भी सबकैटेगरी पर क्लिक करके आप सिर्फ़ उसी सबकैटेगरी की तारीख़-वार एंट्रीज़ और ग्राफ़ देख सकते हैं।"
            ),
            meaningTip = "हर महीने के अंत में Stats देखकर आप आसानी से पहचान सकते हैं कि किस खर्च में बचत की जा सकती है।"
        ),
        HelpChapter(
            id = "budgets_repeat",
            title = "7. मासिक बजट (Budget), रिपीट नियम और बुकमार्क",
            summary = "बजट से फालतू खर्च रोकें, रिपीट से हर महीने के फिक्स बिल आसान बनाएँ और बुकमार्क से समय बचाएँ।",
            steps = listOf(
                "Budget (बजट): Accounts → Budget (या More → Configuration → Budget Setting) में जाकर हर कैटेगरी की मासिक सीमा तय करें। 80% खर्च होने पर पीली चेतावनी और 100% पार होने पर लाल अलर्ट दिखता है।",
                "Repeat Setting: किराया, बिजली बिल, EMI या सैलरी जोड़ते समय Repeat चुनें, और More → Configuration → Repeat Setting से उन्हें चालू, बंद या तुरंत पोस्ट करें।",
                "Bookmarks: रोज़ होने वाले खर्च (जैसे दूध, चाय या किराया) पर स्टार (★) दबाकर बुकमार्क करें, ताकि More → Bookmarks से एक क्लिक में एंट्री जुड़ जाए।"
            ),
            meaningTip = "बजट लगाने से आपका कोई खर्च रुकता नहीं है, बल्कि यह आपको समय रहते चेतावनी देता है कि तय सीमा पूरी होने वाली है।"
        ),
        HelpChapter(
            id = "more_security",
            title = "8. More सेटिंग्स, कैलकुलेटर (CalcBox), बैकअप और पिन लॉक",
            summary = "More (Settings) टैब से आप ऐप को अपनी पसंद के हिसाब से बदल सकते हैं और अपने डेटा को पूरी तरह सुरक्षित रख सकते हैं।",
            steps = listOf(
                "Configuration: यहाँ से मुख्य करेंसी, स्टार्ट स्क्रीन (Daily/Calendar), महीने की शुरुआती तारीख़, टैग, लाइट/डार्क थीम (Style) और भाषा सेट कर सकते हैं।",
                "CalcBox: रोज़मर्रा के किसी भी हिसाब-किताब के लिए More → CalcBox में अलग से पूरा कैलकुलेटर दिया गया है।",
                "Backup: More → Backup में जाकर अपने पूरे हिसाब को Excel (CSV) शीट में डाउनलोड करें, JSON बैकअप फ़ाइल सेव करें या पुरानी बैकअप फ़ाइल वापस Restore करें।",
                "Passcode (पिन लॉक): More में Passcode पर क्लिक करके 4 अंकों का पिन लॉक लगाएँ ताकि आपके अलावा कोई और आपका हिसाब न देख सके।"
            ),
            meaningTip = "क्लाउड सुरक्षा: आपका सारा डेटा आपके Google अकाउंट के साथ सुरक्षित सिंक रहता है, इसलिए फोन बदलने पर भी हिसाब सुरक्षित रहता है।"
        )
    )
}

class HelpGuideViewModel : ViewModel() {

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "languageName" to Schema.string(description = "Human readable language name"),
            "bcp47Locale" to Schema.string(description = "Valid BCP-47 locale tag for Android TextToSpeech, e.g. mr-IN, ta-IN, fr-FR, ne-NP, hi-IN"),
            "chapters" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "id" to Schema.string(),
                        "title" to Schema.string(),
                        "summary" to Schema.string(),
                        "steps" to Schema.array(items = Schema.string()),
                        "meaningTip" to Schema.string()
                    )
                )
            )
        )
    )

    private fun createTranslationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a warm, friendly, crystal-clear personal finance guide translator. " +
                        "Translate every chapter of the RupeeLedger user guide into the exact requested language " +
                        "using very simple, natural, everyday words that even a first-time smartphone user can understand " +
                        "when reading OR listening aloud via female Text-to-Speech. Keep UI button names like 'Transactions', " +
                        "'Stats', 'Accounts', 'More', '+', 'Deposit', 'Withdrawal', 'Balance' understandable alongside local meaning. " +
                        "Return the exact same 8 chapter IDs in order and an accurate BCP-47 locale tag."
                )
            }
        )

    private val primaryModel by lazy {
        createTranslationModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createTranslationModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val cache = mutableMapOf<String, HelpTranslationState.Ready>(
        "hi" to HelpTranslationState.Ready("हिन्दी", "hi-IN", HelpGuideDefaults.hindiChapters),
        "hindi" to HelpTranslationState.Ready("हिन्दी", "hi-IN", HelpGuideDefaults.hindiChapters),
        "हिन्दी" to HelpTranslationState.Ready("हिन्दी", "hi-IN", HelpGuideDefaults.hindiChapters),
        "en" to HelpTranslationState.Ready("English", "en-IN", HelpGuideDefaults.englishChapters),
        "english" to HelpTranslationState.Ready("English", "en-IN", HelpGuideDefaults.englishChapters)
    )

    private val _state = MutableStateFlow<HelpTranslationState>(
        HelpTranslationState.Ready("हिन्दी", "hi-IN", HelpGuideDefaults.hindiChapters)
    )
    val state: StateFlow<HelpTranslationState> = _state.asStateFlow()

    fun selectLanguage(languageLabel: String, preferredLocale: String? = null) {
        val cleaned = languageLabel.trim()
        if (cleaned.isEmpty()) return

        val cacheKey = cleaned.lowercase()
        cache[cacheKey]?.let { cached ->
            _state.value = cached
            return
        }

        // Check preset match by code or display name
        val preset = HelpGuideDefaults.presets.firstOrNull {
            it.code.equals(cleaned, ignoreCase = true) || it.displayName.equals(cleaned, ignoreCase = true)
        }
        val localeHint = preferredLocale ?: preset?.bcp47Locale
        val targetName = preset?.displayName ?: cleaned

        viewModelScope.launch {
            _state.value = HelpTranslationState.Loading(targetName)
            try {
                val sourceJson = buildSourceJsonPayload()
                val prompt = buildString {
                    append("Translate the following RupeeLedger app user guide into: ")
                    append(targetName)
                    if (!localeHint.isNullOrBlank()) {
                        append(" (preferred BCP-47 locale: ")
                        append(localeHint)
                        append(")")
                    }
                    append(".\nKeep every chapter detailed, super easy to understand, and pleasant to listen to in audio.\nSource JSON:\n")
                    append(sourceJson)
                }

                val rawJson = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (rawJson.isBlank()) {
                    _state.value = HelpTranslationState.Error(targetName, "Empty translation response. Please try again.")
                    return@launch
                }

                val parsed = parseTranslatedGuide(rawJson, targetName, localeHint ?: "en-IN")
                cache[cacheKey] = parsed
                cache[targetName.lowercase()] = parsed
                _state.value = parsed
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Help guide translation timed out", e)
                _state.value = HelpTranslationState.Error(targetName, "Translation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Help guide translation failed", e)
                _state.value = HelpTranslationState.Error(
                    targetName,
                    e.localizedMessage ?: "Could not translate right now. Check internet connection and try again."
                )
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun buildSourceJsonPayload(): String {
        val root = JSONObject()
        val arr = org.json.JSONArray()
        HelpGuideDefaults.englishChapters.forEach { ch ->
            val obj = JSONObject()
            obj.put("id", ch.id)
            obj.put("title", ch.title)
            obj.put("summary", ch.summary)
            val stepsArr = org.json.JSONArray()
            ch.steps.forEach { stepsArr.put(it) }
            obj.put("steps", stepsArr)
            obj.put("meaningTip", ch.meaningTip)
            arr.put(obj)
        }
        root.put("chapters", arr)
        return root.toString()
    }

    private fun parseTranslatedGuide(
        jsonString: String,
        fallbackName: String,
        fallbackLocale: String
    ): HelpTranslationState.Ready {
        val root = JSONObject(jsonString)
        val langName = root.optString("languageName").ifBlank { fallbackName }
        val localeTag = root.optString("bcp47Locale").ifBlank { fallbackLocale }
        val arr = root.getJSONArray("chapters")
        val chapters = mutableListOf<HelpChapter>()
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val stepsArr = item.optJSONArray("steps")
            val steps = mutableListOf<String>()
            if (stepsArr != null) {
                for (j in 0 until stepsArr.length()) {
                    val s = stepsArr.optString(j)
                    if (s.isNotBlank()) steps.add(s)
                }
            }
            chapters.add(
                HelpChapter(
                    id = item.optString("id").ifBlank { "ch_$i" },
                    title = item.optString("title"),
                    summary = item.optString("summary"),
                    steps = steps,
                    meaningTip = item.optString("meaningTip")
                )
            )
        }
        return HelpTranslationState.Ready(
            languageName = langName,
            bcp47Locale = localeTag,
            chapters = if (chapters.isNotEmpty()) chapters else HelpGuideDefaults.englishChapters
        )
    }
}
