import Foundation

struct City: Identifiable, Hashable {
    let id: String
    let arabic: String
    let country: String
    let latitude: Double
    let longitude: Double
    let zone: String

    var english: String { id }
    var timeZone: TimeZone { TimeZone(identifier: zone) ?? .current }

    init(_ id: String, _ arabic: String, _ country: String, _ latitude: Double, _ longitude: Double, _ zone: String) {
        self.id = id
        self.arabic = arabic
        self.country = country
        self.latitude = latitude
        self.longitude = longitude
        self.zone = zone
    }

    static let cairo = all[0]

    static func named(_ id: String?) -> City { all.first { $0.id == id } ?? cairo }

    /// To add a city, add a line here and run ./install.sh again.
    static let all: [City] = [
        City("Cairo", "القاهرة", "Egypt", 30.0444, 31.2357, "Africa/Cairo"),
        City("Giza", "الجيزة", "Egypt", 30.0131, 31.2089, "Africa/Cairo"),
        City("Alexandria", "الإسكندرية", "Egypt", 31.2001, 29.9187, "Africa/Cairo"),
        City("Port Said", "بورسعيد", "Egypt", 31.2653, 32.3019, "Africa/Cairo"),
        City("Suez", "السويس", "Egypt", 29.9668, 32.5498, "Africa/Cairo"),
        City("Ismailia", "الإسماعيلية", "Egypt", 30.5965, 32.2715, "Africa/Cairo"),
        City("Damietta", "دمياط", "Egypt", 31.4165, 31.8133, "Africa/Cairo"),
        City("Mansoura", "المنصورة", "Egypt", 31.0409, 31.3785, "Africa/Cairo"),
        City("Tanta", "طنطا", "Egypt", 30.7865, 31.0004, "Africa/Cairo"),
        City("Zagazig", "الزقازيق", "Egypt", 30.5877, 31.5020, "Africa/Cairo"),
        City("Fayoum", "الفيوم", "Egypt", 29.3084, 30.8428, "Africa/Cairo"),
        City("Minya", "المنيا", "Egypt", 28.1099, 30.7503, "Africa/Cairo"),
        City("Asyut", "أسيوط", "Egypt", 27.1809, 31.1837, "Africa/Cairo"),
        City("Sohag", "سوهاج", "Egypt", 26.5591, 31.6957, "Africa/Cairo"),
        City("Luxor", "الأقصر", "Egypt", 25.6872, 32.6396, "Africa/Cairo"),
        City("Aswan", "أسوان", "Egypt", 24.0889, 32.8998, "Africa/Cairo"),
        City("Hurghada", "الغردقة", "Egypt", 27.2579, 33.8116, "Africa/Cairo"),
        City("Sharm El Sheikh", "شرم الشيخ", "Egypt", 27.9158, 34.3300, "Africa/Cairo"),
        City("Marsa Matruh", "مرسى مطروح", "Egypt", 31.3543, 27.2373, "Africa/Cairo"),
        City("Makkah", "مكة المكرمة", "Saudi Arabia", 21.4225, 39.8262, "Asia/Riyadh"),
        City("Madinah", "المدينة المنورة", "Saudi Arabia", 24.4672, 39.6111, "Asia/Riyadh"),
        City("Riyadh", "الرياض", "Saudi Arabia", 24.7136, 46.6753, "Asia/Riyadh"),
        City("Jeddah", "جدة", "Saudi Arabia", 21.4858, 39.1925, "Asia/Riyadh"),
        City("Dubai", "دبي", "UAE", 25.2048, 55.2708, "Asia/Dubai"),
        City("Abu Dhabi", "أبوظبي", "UAE", 24.4539, 54.3773, "Asia/Dubai"),
        City("Doha", "الدوحة", "Qatar", 25.2854, 51.5310, "Asia/Qatar"),
        City("Kuwait City", "الكويت", "Kuwait", 29.3759, 47.9774, "Asia/Kuwait"),
        City("Manama", "المنامة", "Bahrain", 26.2235, 50.5876, "Asia/Bahrain"),
        City("Muscat", "مسقط", "Oman", 23.5880, 58.3829, "Asia/Muscat"),
        City("Jerusalem", "القدس", "Palestine", 31.7683, 35.2137, "Asia/Hebron"),
        City("Amman", "عمّان", "Jordan", 31.9539, 35.9106, "Asia/Amman"),
        City("Beirut", "بيروت", "Lebanon", 33.8938, 35.5018, "Asia/Beirut"),
        City("Damascus", "دمشق", "Syria", 33.5138, 36.2765, "Asia/Damascus"),
        City("Baghdad", "بغداد", "Iraq", 33.3152, 44.3661, "Asia/Baghdad"),
        City("Khartoum", "الخرطوم", "Sudan", 15.5007, 32.5599, "Africa/Khartoum"),
        City("Tripoli", "طرابلس", "Libya", 32.8872, 13.1913, "Africa/Tripoli"),
        City("Tunis", "تونس", "Tunisia", 36.8065, 10.1815, "Africa/Tunis"),
        City("Algiers", "الجزائر", "Algeria", 36.7538, 3.0588, "Africa/Algiers"),
        City("Casablanca", "الدار البيضاء", "Morocco", 33.5731, -7.5898, "Africa/Casablanca"),
        City("Istanbul", "إسطنبول", "Turkey", 41.0082, 28.9784, "Europe/Istanbul"),
        City("Berlin", "برلين", "Germany", 52.5200, 13.4050, "Europe/Berlin"),
        City("Hamburg", "هامبورغ", "Germany", 53.5511, 9.9937, "Europe/Berlin"),
        City("Munich", "ميونخ", "Germany", 48.1351, 11.5820, "Europe/Berlin"),
        City("Cologne", "كولونيا", "Germany", 50.9375, 6.9603, "Europe/Berlin"),
        City("Frankfurt", "فرانكفورت", "Germany", 50.1109, 8.6821, "Europe/Berlin"),
        City("Stuttgart", "شتوتغارت", "Germany", 48.7758, 9.1829, "Europe/Berlin"),
        City("Düsseldorf", "دوسلدورف", "Germany", 51.2277, 6.7735, "Europe/Berlin"),
        City("Leipzig", "لايبزيغ", "Germany", 51.3397, 12.3731, "Europe/Berlin"),
        City("Vienna", "فيينا", "Austria", 48.2082, 16.3738, "Europe/Vienna"),
        City("Zurich", "زيورخ", "Switzerland", 47.3769, 8.5417, "Europe/Zurich"),
        City("London", "لندن", "United Kingdom", 51.5074, -0.1278, "Europe/London"),
        City("Paris", "باريس", "France", 48.8566, 2.3522, "Europe/Paris"),
        City("Amsterdam", "أمستردام", "Netherlands", 52.3676, 4.9041, "Europe/Amsterdam"),
        City("Brussels", "بروكسل", "Belgium", 50.8503, 4.3517, "Europe/Brussels"),
        City("Rome", "روما", "Italy", 41.9028, 12.4964, "Europe/Rome"),
        City("Madrid", "مدريد", "Spain", 40.4168, -3.7038, "Europe/Madrid"),
        City("Stockholm", "ستوكهولم", "Sweden", 59.3293, 18.0686, "Europe/Stockholm"),
        City("Karachi", "كراتشي", "Pakistan", 24.8607, 67.0011, "Asia/Karachi"),
        City("Lahore", "لاهور", "Pakistan", 31.5204, 74.3587, "Asia/Karachi"),
        City("Delhi", "دلهي", "India", 28.6139, 77.2090, "Asia/Kolkata"),
        City("Dhaka", "دكا", "Bangladesh", 23.8103, 90.4125, "Asia/Dhaka"),
        City("Jakarta", "جاكرتا", "Indonesia", -6.2088, 106.8456, "Asia/Jakarta"),
        City("Kuala Lumpur", "كوالالمبور", "Malaysia", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        City("Singapore", "سنغافورة", "Singapore", 1.3521, 103.8198, "Asia/Singapore"),
        City("Lagos", "لاغوس", "Nigeria", 6.5244, 3.3792, "Africa/Lagos"),
        City("New York", "نيويورك", "United States", 40.7128, -74.0060, "America/New_York"),
        City("Chicago", "شيكاغو", "United States", 41.8781, -87.6298, "America/Chicago"),
        City("Houston", "هيوستن", "United States", 29.7604, -95.3698, "America/Chicago"),
        City("Los Angeles", "لوس أنجلوس", "United States", 34.0522, -118.2437, "America/Los_Angeles"),
        City("Toronto", "تورونتو", "Canada", 43.6532, -79.3832, "America/Toronto"),
        City("Sydney", "سيدني", "Australia", -33.8688, 151.2093, "Australia/Sydney"),
    ]
}
