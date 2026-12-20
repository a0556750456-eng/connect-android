# Connect

אפליקציית תקשורת Android בעברית (RTL), המבוססת על Kotlin, Jetpack Compose ו-Supabase.

## מה כבר קיים
- שלד Android עם Kotlin ו-Jetpack Compose.
- מסכי הרשמה והתחברות באמצעות אימייל וסיסמה.
- שמירת session והתחברות חוזרת.
- יצירת פרופיל אוטומטית אחרי הרשמה.
- סכמת בסיס נתונים לשיחות, משתתפים והודעות.
- Row Level Security (RLS) לטבלאות.
- Storage buckets לתמונות פרופיל ולקובצי שיחה.
- Realtime מופעל עבור טבלת ההודעות.

## בנייה מקומית
1. פתח את המאגר ב-Android Studio.
2. ודא שמותקן JDK 17 ו-Android SDK 36 (compileSdk).
3. אפשר ל-Gradle לבצע Sync.
4. הרץ את אפליקציית app במכשיר Android או באמולטור.

הפרויקט כולל כתובת Supabase ומפתח **publishable** שמיועדים לשימוש באפליקציית לקוח. אין להוסיף למאגר מפתח `secret` או `service_role`. הרשאות הנתונים נאכפות באמצעות RLS.

אפשר להחליף הגדרות מקומיות בקובץ `local.properties`:
```properties
SUPABASE_URL=https://wayqgxtgcbkarbvfkneh.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_REPLACE_WITH_YOUR_PROJECT_KEY
```

הקובץ `local.properties` מוחרג מ-Git.

## שלבים הבאים
- מסך ראשוני לפרופיל, חיפוש משתמשים ואנשי קשר (נוסף בשלב 1).
- שלב 2 בתהליך: מסך שיחות פרטיות, פתיחת שיחה מאיש קשר, טעינת הודעות ושליחת הודעות טקסט.
- רשימת שיחות פרטיות עם תצוגה מקדימה של ההודעה האחרונה.
- האזנה לכניסת הודעות בזמן אמת באמצעות Supabase Realtime.
- עדכון last_read_at בעת פתיחת שיחה וקבלת הודעה; סימון נשלח/נקרא להודעה האחרונה.
- יצירה מאובטחת של שיחות פרטיות דרך RPC.
- העלאת תמונות וקבצים לשיחה דרך בורר הקבצים של Android (עד 20MB לקובץ), עם קישורי גישה חתומים וקצרי-תוקף ל-bucket הפרטי chat-media.
- תצוגת תמונות בתוך השיחה, מחיקה/הורדה מנוהלת של קבצים, הודעות קוליות ושיחות קול/וידאו באמצעות WebRTC.

## אבטחה
כל טבלה בסכמת public מוגנת ב-RLS. מפתחות secret/service_role אינם נכללים בקוד Android.
