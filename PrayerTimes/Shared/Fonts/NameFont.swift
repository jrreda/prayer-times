import CoreText
import SwiftUI

extension FontChoice {
    /// The font file's name, the font's own name, and how far it reaches above and below the line.
    private var file: (name: String, font: String, ascent: CGFloat, descent: CGFloat)? {
        switch self {
        case .arefRuqaa: ("ArefRuqaa-Bold", "ArefRuqaa-Bold", 1.221, 0.342)
        case .reemKufi: ("ReemKufi", "ReemKufi_SemiBold", 1.1, 0.4)
        case .rakkas: ("Rakkas-Regular", "Rakkas-Regular", 1.046, 0.445)
        case .amiri: ("Amiri-Bold", "Amiri-Bold", 1.124, 0.634)
        case .gulzar: ("Gulzar-Regular", "Gulzar-Regular", 1.5, 1.2)
        case .plain: nil
        }
    }

    /// Makes the fonts look equally large.
    private var scale: CGFloat {
        switch self {
        case .arefRuqaa, .rakkas: 1
        case .reemKufi, .plain: 0.93
        case .amiri: 1.06
        case .gulzar: 1.02
        }
    }

    func font(_ size: CGFloat) -> Font {
        guard let file else { return .system(size: size * scale, weight: .semibold, design: .rounded) }
        _ = Self.registered
        return .custom(file.font, fixedSize: size * scale)
    }

    /// Gives every font the same line height, so changing it does not move the rest of the widget.
    func padding(_ size: CGFloat) -> EdgeInsets {
        let (ascent, descent) = file.map { ($0.ascent, $0.descent) } ?? (0.95, 0.24)
        return EdgeInsets(
            top: (0.98 - ascent * scale) * size, leading: 0,
            bottom: (0.1 - descent * scale) * size, trailing: 0)
    }

    private static let registered: Void = {
        for url in allCases.compactMap(\.file).compactMap({ Bundle.main.url(forResource: $0.name, withExtension: "ttf") }) {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
    }()
}
