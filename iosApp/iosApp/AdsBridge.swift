import GoogleMobileAds
import Shared
import UIKit
import UserMessagingPlatform

/// Implements the Kotlin `AdsBridge` protocol exported from the Shared framework: Google's
/// consent form (UMP), starting the Mobile Ads SDK, and native ads drawn like feed posts.
final class IosAdsBridge: NSObject, AdsBridge {

    private var sdkStarted = false

    func start(listener: AdsStartListener) {
        let consent = ConsentInformation.shared
        consent.requestConsentInfoUpdate(with: RequestParameters()) { [weak self] error in
            guard let self else { return }
            if error != nil {
                // Offline or Google unreachable: an earlier launch's consent may still allow ads.
                self.startSDKIfAllowed(listener)
                return
            }
            // Shows the form only where the law requires one and it hasn't been answered yet.
            // With an IDFA message set up in AdMob, it also asks for App Tracking Transparency.
            ConsentForm.loadAndPresentIfRequired(from: topViewController()) { _ in
                listener.onPrivacyOptionsRequired(required: consent.privacyOptionsRequirementStatus == .required)
                self.startSDKIfAllowed(listener)
            }
        }
        // Consent given on an earlier launch still holds while the update above is in flight.
        startSDKIfAllowed(listener)
    }

    private func startSDKIfAllowed(_ listener: AdsStartListener) {
        guard !sdkStarted, ConsentInformation.shared.canRequestAds else { return }
        sdkStarted = true
        MobileAds.shared.start { _ in
            DispatchQueue.main.async { listener.onReady() }
        }
    }

    func showPrivacyOptions() {
        ConsentForm.presentPrivacyOptionsForm(from: topViewController()) { _ in }
    }

    func makeNativeAdView(slotKey: String, adUnitId: String, style: NativeAdStyle, listener: NativeAdViewListener) -> UIView {
        let view = NativeAdPostView(listener: listener)
        view.apply(style)
        NativeAdStore.shared.ad(for: slotKey, unitId: adUnitId) { [weak view] ad in
            view?.show(ad)
        }
        return view
    }

    func restyle(view: UIView, style: NativeAdStyle) {
        (view as? NativeAdPostView)?.apply(style)
    }
}

// MARK: - Loaded ads

/// Loaded ads by slot, so scrolling away and back shows the same ad instead of requesting a
/// new one. Native ads go stale after an hour, so older ones are replaced. Main thread only.
private final class NativeAdStore: NSObject, NativeAdLoaderDelegate {
    static let shared = NativeAdStore()

    private static let maxAge: TimeInterval = 55 * 60
    private static let retryAfter: TimeInterval = 60
    private static let maxKept = 12

    private final class Slot {
        var ad: NativeAd?
        var loadedAt = Date.distantPast
        var failedAt = Date.distantPast
        var loader: AdLoader?
        var waiters: [(NativeAd) -> Void] = []
    }

    private var slots: [String: Slot] = [:]
    private var recent: [String] = [] // least recently shown first

    func ad(for key: String, unitId: String, completion: @escaping (NativeAd) -> Void) {
        let slot = slots[key] ?? Slot()
        slots[key] = slot
        recent.removeAll { $0 == key }
        recent.append(key)
        trim()

        let now = Date()
        if let ad = slot.ad {
            completion(ad)
            if now.timeIntervalSince(slot.loadedAt) < Self.maxAge { return }
        }
        slot.waiters.append(completion)
        guard slot.loader == nil, now.timeIntervalSince(slot.failedAt) > Self.retryAfter else { return }

        let media = NativeAdMediaAdLoaderOptions()
        media.mediaAspectRatio = .any
        let viewOptions = NativeAdViewAdOptions()
        viewOptions.preferredAdChoicesPosition = .topRightCorner
        let loader = AdLoader(
            adUnitID: unitId,
            rootViewController: topViewController(),
            adTypes: [.native],
            options: [media, viewOptions]
        )
        loader.delegate = self
        slot.loader = loader
        loader.load(Request())
    }

    private func slot(of loader: AdLoader) -> Slot? {
        slots.values.first { $0.loader === loader }
    }

    func adLoader(_ adLoader: AdLoader, didReceive nativeAd: NativeAd) {
        guard let slot = slot(of: adLoader) else { return }
        slot.loader = nil
        slot.ad = nativeAd
        slot.loadedAt = Date()
        let waiters = slot.waiters
        slot.waiters = []
        waiters.forEach { $0(nativeAd) }
    }

    func adLoader(_ adLoader: AdLoader, didFailToReceiveAdWithError error: Error) {
        guard let slot = slot(of: adLoader) else { return }
        slot.loader = nil
        slot.failedAt = Date()
        slot.waiters = []
    }

    private func trim() {
        while recent.count > Self.maxKept {
            slots.removeValue(forKey: recent.removeFirst())
        }
    }
}

// MARK: - The post-shaped ad

/// A native ad laid out like the app's PostCard: the advertiser's icon in the avatar's place,
/// the headline as the name with a "Sponsored" badge, then body, media and a call-to-action
/// pill, and the same divider underneath. System fonts at Material's sizes, like the posts.
private final class NativeAdPostView: UIView {

    private let listener: NativeAdViewListener
    private let adView = NativeAdView()
    private let iconView = UIImageView()
    private let initialLabel = UILabel()
    private let headlineLabel = UILabel()
    private let badgeLabel = PaddedLabel(insets: UIEdgeInsets(top: 1, left: 5, bottom: 1, right: 5))
    private let advertiserLabel = UILabel()
    private let bodyLabel = UILabel()
    private let mediaView = MediaView()
    private let ctaLabel = PaddedLabel(insets: UIEdgeInsets(top: 6, left: 14, bottom: 6, right: 14))
    private let ctaRow = UIStackView()
    private let divider = UIView()
    private var mediaAspect: NSLayoutConstraint?
    private var reportedHeight: CGFloat = -1
    private var style: NativeAdStyle?

    init(listener: NativeAdViewListener) {
        self.listener = listener
        super.init(frame: .zero)
        clipsToBounds = true
        build()
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    private func build() {
        adView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(adView)
        NSLayoutConstraint.activate([
            // No bottom pin: the ad sizes itself and the height goes back to Compose.
            adView.topAnchor.constraint(equalTo: topAnchor),
            adView.leadingAnchor.constraint(equalTo: leadingAnchor),
            adView.trailingAnchor.constraint(equalTo: trailingAnchor),
        ])

        iconView.contentMode = .scaleAspectFill
        iconView.layer.cornerRadius = 20
        iconView.clipsToBounds = true
        initialLabel.font = .systemFont(ofSize: 16, weight: .bold)
        initialLabel.textAlignment = .center
        initialLabel.translatesAutoresizingMaskIntoConstraints = false
        iconView.addSubview(initialLabel)
        NSLayoutConstraint.activate([
            iconView.widthAnchor.constraint(equalToConstant: 40),
            iconView.heightAnchor.constraint(equalToConstant: 40),
            initialLabel.centerXAnchor.constraint(equalTo: iconView.centerXAnchor),
            initialLabel.centerYAnchor.constraint(equalTo: iconView.centerYAnchor),
        ])

        headlineLabel.font = .systemFont(ofSize: 14, weight: .bold)
        headlineLabel.lineBreakMode = .byTruncatingTail
        headlineLabel.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        headlineLabel.setContentHuggingPriority(.required, for: .horizontal)

        badgeLabel.text = "Sponsored"
        badgeLabel.font = .systemFont(ofSize: 11, weight: .bold)
        badgeLabel.layer.cornerRadius = 6
        badgeLabel.clipsToBounds = true
        badgeLabel.setContentCompressionResistancePriority(.required, for: .horizontal)
        badgeLabel.setContentHuggingPriority(.required, for: .horizontal)

        advertiserLabel.font = .systemFont(ofSize: 12)
        advertiserLabel.lineBreakMode = .byTruncatingTail
        advertiserLabel.setContentCompressionResistancePriority(UILayoutPriority(200), for: .horizontal)
        advertiserLabel.setContentHuggingPriority(.required, for: .horizontal)

        // Takes the leftover width, and keeps clear of the AdChoices mark the SDK draws in the
        // top-right corner (where a post has its ⋯ menu).
        let headerSpacer = UIView()
        headerSpacer.setContentHuggingPriority(.defaultLow, for: .horizontal)
        headerSpacer.widthAnchor.constraint(greaterThanOrEqualToConstant: 22).isActive = true

        let header = UIStackView(arrangedSubviews: [headlineLabel, badgeLabel, advertiserLabel, headerSpacer])
        header.axis = .horizontal
        header.alignment = .center
        header.spacing = 5

        bodyLabel.numberOfLines = 4
        bodyLabel.lineBreakMode = .byTruncatingTail

        mediaView.contentMode = .scaleAspectFill
        mediaView.layer.cornerRadius = 12
        mediaView.clipsToBounds = true

        ctaLabel.font = .systemFont(ofSize: 14, weight: .semibold)
        ctaLabel.layer.borderWidth = 1
        ctaLabel.clipsToBounds = true
        // The NativeAdView handles the tap; the label must not swallow it.
        ctaLabel.isUserInteractionEnabled = false
        let ctaSpacer = UIView()
        ctaSpacer.setContentHuggingPriority(.defaultLow, for: .horizontal)
        ctaRow.addArrangedSubview(ctaSpacer)
        ctaRow.addArrangedSubview(ctaLabel)
        ctaRow.axis = .horizontal

        let mediaWrap = UIView()
        mediaView.translatesAutoresizingMaskIntoConstraints = false
        mediaWrap.addSubview(mediaView)
        NSLayoutConstraint.activate([
            mediaView.topAnchor.constraint(equalTo: mediaWrap.topAnchor, constant: 2),
            mediaView.leadingAnchor.constraint(equalTo: mediaWrap.leadingAnchor),
            mediaView.trailingAnchor.constraint(equalTo: mediaWrap.trailingAnchor),
            mediaView.bottomAnchor.constraint(equalTo: mediaWrap.bottomAnchor),
        ])

        let column = UIStackView(arrangedSubviews: [header, bodyLabel, mediaWrap, ctaRow])
        column.axis = .vertical
        column.spacing = 6

        let row = UIStackView(arrangedSubviews: [iconView, column])
        row.axis = .horizontal
        row.alignment = .top
        row.spacing = 10
        row.translatesAutoresizingMaskIntoConstraints = false
        adView.addSubview(row)

        divider.translatesAutoresizingMaskIntoConstraints = false
        adView.addSubview(divider)

        NSLayoutConstraint.activate([
            row.topAnchor.constraint(equalTo: adView.topAnchor, constant: 12),
            row.leadingAnchor.constraint(equalTo: adView.leadingAnchor, constant: 12),
            row.trailingAnchor.constraint(equalTo: adView.trailingAnchor, constant: -12),
            divider.topAnchor.constraint(equalTo: row.bottomAnchor, constant: 12),
            divider.leadingAnchor.constraint(equalTo: adView.leadingAnchor),
            divider.trailingAnchor.constraint(equalTo: adView.trailingAnchor),
            divider.heightAnchor.constraint(equalToConstant: 1),
            divider.bottomAnchor.constraint(equalTo: adView.bottomAnchor),
        ])

        adView.iconView = iconView
        adView.headlineView = headlineLabel
        adView.advertiserView = advertiserLabel
        adView.bodyView = bodyLabel
        adView.mediaView = mediaView
        adView.callToActionView = ctaLabel
    }

    func apply(_ style: NativeAdStyle) {
        self.style = style
        let text = UIColor(argb: style.text)
        let muted = UIColor(argb: style.muted)
        let accent = UIColor(argb: style.accent)
        headlineLabel.textColor = text
        bodyLabel.textColor = text
        if let body = bodyLabel.attributedText?.string { setBody(body) }
        advertiserLabel.textColor = muted
        badgeLabel.textColor = muted
        badgeLabel.backgroundColor = UIColor(argb: style.badgeFill)
        initialLabel.textColor = muted
        iconView.backgroundColor = iconView.image == nil ? UIColor(argb: style.badgeFill) : .clear
        ctaLabel.textColor = accent
        ctaLabel.layer.borderColor = accent.withAlphaComponent(0.5).cgColor
        divider.backgroundColor = UIColor(argb: style.divider)
    }

    func show(_ ad: NativeAd) {
        headlineLabel.text = ad.headline
        initialLabel.text = ad.headline?.first.map { String($0).uppercased() }
        iconView.image = ad.icon?.image
        initialLabel.isHidden = iconView.image != nil

        advertiserLabel.text = ad.advertiser
        advertiserLabel.isHidden = (ad.advertiser ?? "").isEmpty
        setBody(ad.body ?? "")
        bodyLabel.isHidden = (ad.body ?? "").isEmpty
        ctaLabel.text = ad.callToAction
        ctaRow.isHidden = (ad.callToAction ?? "").isEmpty

        // Same rule as post media: landscape keeps its shape, portrait is cut square.
        let raw = ad.mediaContent.aspectRatio
        let aspect = raw > 0 ? min(max(raw, 1), 1.9) : 1
        mediaAspect?.isActive = false
        mediaAspect = mediaView.heightAnchor.constraint(equalTo: mediaView.widthAnchor, multiplier: 1 / aspect)
        mediaAspect?.isActive = true
        mediaView.mediaContent = ad.mediaContent

        if let style { apply(style) }
        // Registers the asset views for taps and impressions; set after they're filled in.
        adView.nativeAd = ad
        setNeedsLayout()
    }

    private func setBody(_ body: String) {
        let paragraph = NSMutableParagraphStyle()
        paragraph.minimumLineHeight = 20
        paragraph.maximumLineHeight = 20
        paragraph.lineBreakMode = .byTruncatingTail
        bodyLabel.attributedText = NSAttributedString(string: body, attributes: [
            .font: UIFont.systemFont(ofSize: 14),
            .foregroundColor: bodyLabel.textColor ?? .label,
            .paragraphStyle: paragraph,
        ])
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        ctaLabel.layer.cornerRadius = ctaLabel.bounds.height / 2
        reportHeight()
    }

    /// Measures the ad at the width Compose gave it (the screen's, before the first layout).
    private func reportHeight() {
        var height: CGFloat = 0
        if adView.nativeAd != nil {
            let width = bounds.width > 0 ? bounds.width : (window?.bounds.width ?? UIScreen.main.bounds.width)
            height = ceil(adView.systemLayoutSizeFitting(
                CGSize(width: width, height: UIView.layoutFittingCompressedSize.height),
                withHorizontalFittingPriority: .required,
                verticalFittingPriority: .fittingSizeLevel
            ).height)
        }
        guard height != reportedHeight else { return }
        reportedHeight = height
        listener.onHeightChanged(height: Double(height))
    }
}

/// A label with padding around its text, for the badge and the call-to-action pill.
private final class PaddedLabel: UILabel {
    private let insets: UIEdgeInsets

    init(insets: UIEdgeInsets) {
        self.insets = insets
        super.init(frame: .zero)
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    override func drawText(in rect: CGRect) {
        super.drawText(in: rect.inset(by: insets))
    }

    override var intrinsicContentSize: CGSize {
        let size = super.intrinsicContentSize
        return CGSize(width: size.width + insets.left + insets.right, height: size.height + insets.top + insets.bottom)
    }
}

private extension UIColor {
    /// From the 0xAARRGGBB the Compose theme hands over.
    convenience init(argb: Int64) {
        let v = UInt32(truncatingIfNeeded: argb)
        self.init(
            red: CGFloat((v >> 16) & 0xFF) / 255,
            green: CGFloat((v >> 8) & 0xFF) / 255,
            blue: CGFloat(v & 0xFF) / 255,
            alpha: CGFloat((v >> 24) & 0xFF) / 255
        )
    }
}

/// The view controller Google's forms and ad clicks present from.
private func topViewController() -> UIViewController? {
    let scene = UIApplication.shared.connectedScenes
        .compactMap { $0 as? UIWindowScene }
        .first { $0.activationState == .foregroundActive }
    var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
    while let presented = top?.presentedViewController { top = presented }
    return top
}
