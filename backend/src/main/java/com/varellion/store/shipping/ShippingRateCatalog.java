package com.varellion.store.shipping;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

/**
 * Single authoritative backend source of truth for Egyptian shipping zones,
 * governorate fees, free-shipping thresholds, and estimated delivery SLAs.
 */
public final class ShippingRateCatalog {

    public static final String CURRENCY = "EGP";
    public static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("2500");
    public static final BigDecimal DEFAULT_FALLBACK_FEE = new BigDecimal("60.00");

    public static final BigDecimal FEE_GREATER_CAIRO = new BigDecimal("50.00");
    public static final BigDecimal FEE_ALEXANDRIA_MATROUH = new BigDecimal("60.00");
    public static final BigDecimal FEE_DELTA_CANAL = new BigDecimal("65.00");
    public static final BigDecimal FEE_UPPER_NORTH = new BigDecimal("75.00");
    public static final BigDecimal FEE_UPPER_SOUTH_FRONTIER = new BigDecimal("85.00");

    public static final String DELIVERY_EXPRESS = "1 - 2 يوم عمل (شحن سريع)";
    public static final String DELIVERY_STANDARD = "2 - 3 أيام عمل";
    public static final String DELIVERY_REMOTE = "3 - 5 أيام عمل (محافظات الصعيد والحدود)";

    public static final String DELIVERY_EXPRESS_EN = "1 - 2 business days (Express)";
    public static final String DELIVERY_STANDARD_EN = "2 - 3 business days";
    public static final String DELIVERY_REMOTE_EN = "3 - 5 business days (Upper Egypt & Frontier)";

    public record ShippingZoneRateDto(
            String zoneId,
            String zoneNameAr,
            String zoneNameEn,
            List<String> governorates,
            BigDecimal fee,
            String estimatedDeliveryAr
    ) {
    }

    public record GovernorateShippingRateDto(
            String governorateAr,
            String governorateEn,
            String zoneId,
            BigDecimal fee,
            String estimatedDeliveryAr,
            String estimatedDeliveryEn
    ) {
    }

    public record ShippingRatesConfigDto(
            String currency,
            BigDecimal freeShippingThreshold,
            BigDecimal defaultFallbackFee,
            List<ShippingZoneRateDto> zones,
            List<GovernorateShippingRateDto> governorates
    ) {
    }

    public record ShippingCalculationDto(
            String governorate,
            String resolvedGovernorateAr,
            String resolvedGovernorateEn,
            String zoneId,
            BigDecimal subtotal,
            BigDecimal baseFee,
            BigDecimal shippingFee,
            boolean freeShipping,
            BigDecimal freeShippingThreshold,
            BigDecimal amountForFreeShipping,
            String estimatedDeliveryAr,
            String currency
    ) {
    }

    private static final List<GovernorateShippingRateDto> GOVERNORATES = List.of(
            // Zone 1: Greater Cairo (50.00 EGP)
            gov("القاهرة", "Cairo", "greater_cairo", FEE_GREATER_CAIRO, DELIVERY_EXPRESS, DELIVERY_EXPRESS_EN),
            gov("الجيزة", "Giza", "greater_cairo", FEE_GREATER_CAIRO, DELIVERY_EXPRESS, DELIVERY_EXPRESS_EN),
            gov("القليوبية", "Qalyubia", "greater_cairo", FEE_GREATER_CAIRO, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),

            // Zone 2: Alexandria & Matrouh (60.00 EGP)
            gov("الإسكندرية", "Alexandria", "alexandria", FEE_ALEXANDRIA_MATROUH, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("مطروح", "Matrouh", "alexandria", FEE_ALEXANDRIA_MATROUH, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),

            // Zone 3: Delta & Canal Cities (65.00 EGP)
            gov("الدقهلية", "Dakahlia", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("الغربية", "Gharbia", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("الشرقية", "Sharqia", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("المنوفية", "Monufia", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("كفر الشيخ", "Kafr El-Sheikh", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("البحيرة", "Beheira", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("دمياط", "Damietta", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("بورسعيد", "Port Said", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("الإسماعيلية", "Ismailia", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),
            gov("السويس", "Suez", "delta_canal", FEE_DELTA_CANAL, DELIVERY_STANDARD, DELIVERY_STANDARD_EN),

            // Zone 4: North & Central Upper Egypt (75.00 EGP)
            gov("الفيوم", "Faiyum", "upper_egypt_north", FEE_UPPER_NORTH, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("بني سويف", "Beni Suef", "upper_egypt_north", FEE_UPPER_NORTH, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("المنيا", "Minya", "upper_egypt_north", FEE_UPPER_NORTH, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("أسيوط", "Asyut", "upper_egypt_north", FEE_UPPER_NORTH, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),

            // Zone 5: South Upper Egypt & Frontier (85.00 EGP)
            gov("سوهاج", "Sohag", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("قنا", "Qena", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("الأقصر", "Luxor", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("أسوان", "Aswan", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("البحر الأحمر", "Red Sea", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("الوادي الجديد", "New Valley", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("شمال سيناء", "North Sinai", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN),
            gov("جنوب سيناء", "South Sinai", "upper_egypt_south_frontier", FEE_UPPER_SOUTH_FRONTIER, DELIVERY_REMOTE, DELIVERY_REMOTE_EN)
    );

    private static final List<ShippingZoneRateDto> ZONES = List.of(
            new ShippingZoneRateDto(
                    "greater_cairo",
                    "القاهرة الكبرى والجيزة والقليوبية",
                    "Greater Cairo",
                    List.of("القاهرة", "الجيزة", "القليوبية"),
                    FEE_GREATER_CAIRO,
                    DELIVERY_EXPRESS
            ),
            new ShippingZoneRateDto(
                    "alexandria",
                    "الإسكندرية ومطروح",
                    "Alexandria & Matrouh",
                    List.of("الإسكندرية", "مطروح"),
                    FEE_ALEXANDRIA_MATROUH,
                    DELIVERY_STANDARD
            ),
            new ShippingZoneRateDto(
                    "delta_canal",
                    "محافظات الدلتا ومدن القناة",
                    "Delta & Canal Cities",
                    List.of("الدقهلية", "الغربية", "الشرقية", "المنوفية", "كفر الشيخ", "البحيرة", "دمياط", "بورسعيد", "الإسماعيلية", "السويس"),
                    FEE_DELTA_CANAL,
                    DELIVERY_STANDARD
            ),
            new ShippingZoneRateDto(
                    "upper_egypt_north",
                    "شمال ووسط الصعيد",
                    "North & Central Upper Egypt",
                    List.of("الفيوم", "بني سويف", "المنيا", "أسيوط"),
                    FEE_UPPER_NORTH,
                    DELIVERY_REMOTE
            ),
            new ShippingZoneRateDto(
                    "upper_egypt_south_frontier",
                    "جنوب الصعيد والمحافظات الحدودية",
                    "South Upper Egypt & Frontier",
                    List.of("سوهاج", "قنا", "الأقصر", "أسوان", "البحر الأحمر", "الوادي الجديد", "شمال سيناء", "جنوب سيناء"),
                    FEE_UPPER_SOUTH_FRONTIER,
                    DELIVERY_REMOTE
            )
    );

    private static final ShippingRatesConfigDto CONFIG = new ShippingRatesConfigDto(
            CURRENCY,
            FREE_SHIPPING_THRESHOLD,
            DEFAULT_FALLBACK_FEE,
            ZONES,
            GOVERNORATES
    );

    private ShippingRateCatalog() {
    }

    private static GovernorateShippingRateDto gov(
            String ar,
            String en,
            String zoneId,
            BigDecimal fee,
            String deliveryAr,
            String deliveryEn
    ) {
        return new GovernorateShippingRateDto(ar, en, zoneId, fee, deliveryAr, deliveryEn);
    }

    /**
     * Normalizes Arabic governorate spelling variants (hamza forms, ta marbuta, alif maqsura).
     */
    public static String normalizeArabicGov(String input) {
        if (input == null) {
            return "";
        }
        return input.trim()
                .replace('إ', 'ا')
                .replace('أ', 'ا')
                .replace('آ', 'ا')
                .replace('ة', 'ه')
                .replace('ى', 'ي');
    }

    private static String normalizeEnglishGov(String input) {
        if (input == null) {
            return "";
        }
        return input.trim()
                .replace('-', ' ')
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private static GovernorateShippingRateDto findGovernorate(String governorate) {
        if (governorate == null || governorate.isBlank()) {
            return null;
        }
        String govNorm = normalizeArabicGov(governorate);
        String govEn = normalizeEnglishGov(governorate);

        for (GovernorateShippingRateDto entry : GOVERNORATES) {
            if (govNorm.contains(normalizeArabicGov(entry.governorateAr()))
                    || normalizeEnglishGov(entry.governorateEn()).equals(govEn)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Calculates the estimated delivery duration according to the customer's governorate.
     * Matches {@code OrderService#calculateEstimatedDelivery(String)} rules.
     */
    public static String calculateEstimatedDelivery(String governorate) {
        if (governorate == null || governorate.isBlank()) {
            return DELIVERY_STANDARD;
        }
        String govNorm = normalizeArabicGov(governorate);
        String govEn = normalizeEnglishGov(governorate);
        if (govNorm.contains("القاهره") || govNorm.contains("الجيزه")
                || "cairo".equals(govEn) || "giza".equals(govEn)) {
            return DELIVERY_EXPRESS;
        }
        if (govNorm.contains("الاسكندريه") || "alexandria".equals(govEn)
                || govNorm.contains("الدقهليه") || "dakahlia".equals(govEn)
                || govNorm.contains("الغربيه") || "gharbia".equals(govEn)
                || govNorm.contains("الشرقيه") || "sharqia".equals(govEn)
                || govNorm.contains("المنوفيه") || "monufia".equals(govEn)
                || govNorm.contains("القليوبيه") || "qalyubia".equals(govEn)
                || govNorm.contains("البحيره") || "beheira".equals(govEn)
                || govNorm.contains("كفر الشيخ") || "kafr el sheikh".equals(govEn)
                || govNorm.contains("دمياط") || "damietta".equals(govEn)
                || govNorm.contains("بورسعيد") || "port said".equals(govEn)
                || govNorm.contains("الاسماعيليه") || "ismailia".equals(govEn)
                || govNorm.contains("السويس") || "suez".equals(govEn)) {
            return DELIVERY_STANDARD;
        }
        return DELIVERY_REMOTE;
    }

    /**
     * Calculates authoritative shipping fee according to customer governorate and subtotal.
     * Orders >= 2500 EGP receive free shipping.
     */
    public static BigDecimal calculateAuthoritativeShippingFee(String governorate, BigDecimal subtotal) {
        if (subtotal != null && subtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0) {
            return BigDecimal.ZERO;
        }
        if (governorate == null || governorate.isBlank()) {
            return DEFAULT_FALLBACK_FEE;
        }
        GovernorateShippingRateDto matched = findGovernorate(governorate);
        if (matched != null) {
            return matched.fee();
        }
        return FEE_UPPER_SOUTH_FRONTIER;
    }

    /**
     * Returns the full canonical shipping rate catalog configuration.
     */
    public static ShippingRatesConfigDto getShippingRatesConfig() {
        return CONFIG;
    }

    /**
     * Calculates a complete shipping fee and delivery quote for a governorate and subtotal.
     */
    public static ShippingCalculationDto calculateQuote(String governorate, BigDecimal subtotal) {
        BigDecimal effectiveSubtotal = subtotal != null && subtotal.compareTo(BigDecimal.ZERO) > 0
                ? subtotal
                : BigDecimal.ZERO;
        boolean freeShipping = effectiveSubtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0;
        GovernorateShippingRateDto matched = findGovernorate(governorate);
        BigDecimal baseFee = (governorate == null || governorate.isBlank())
                ? DEFAULT_FALLBACK_FEE
                : (matched != null ? matched.fee() : FEE_UPPER_SOUTH_FRONTIER);
        BigDecimal shippingFee = freeShipping ? BigDecimal.ZERO : baseFee;
        BigDecimal remaining = FREE_SHIPPING_THRESHOLD.subtract(effectiveSubtotal);
        BigDecimal amountForFreeShipping = remaining.compareTo(BigDecimal.ZERO) > 0
                ? remaining
                : BigDecimal.ZERO;
        String estimatedDeliveryAr = calculateEstimatedDelivery(governorate);

        return new ShippingCalculationDto(
                governorate != null ? governorate.trim() : "",
                matched != null ? matched.governorateAr() : null,
                matched != null ? matched.governorateEn() : null,
                matched != null ? matched.zoneId() : null,
                effectiveSubtotal,
                baseFee,
                shippingFee,
                freeShipping,
                FREE_SHIPPING_THRESHOLD,
                amountForFreeShipping,
                estimatedDeliveryAr,
                CURRENCY
        );
    }
}
