package com.medj.ai_bank_statement_analyzer.enrichment.domain;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Normalizes bank transaction descriptors by identifying payment channels, removing variable noise
 * (dates, references, card numbers and locations), and producing consistent, length-limited
 * descriptor keys.
 *
 * <p>Normalization rules are versioned to ensure consistency when comparing descriptors processed
 * at different times.
 */
public final class DescriptorNormalizer {

    /** to be incremented whenever the normalization rules change */
    public static final int VERSION = 3;

    /** Maximum allowed length of a normalized descriptor key. */
    private static final int MAX_KEY_LENGTH = 80;

    /** Associates a descriptor prefix pattern with its corresponding payment channel. */
    private record ChannelRule(Pattern pattern, PaymentChannel channel) {
        static ChannelRule of(String regex, PaymentChannel channel) {
            return new ChannelRule(Pattern.compile(regex), channel);
        }
    }

    /** Ordered and anchored at the start of the descriptor; the first match wins. */
    private static final List<ChannelRule> CHANNEL_RULES =
            List.of(
                    ChannelRule.of(
                            "^(PRLV SEPA|PRELEVEMENT SEPA|PRELEVEMENT|PRLV)\\b",
                            PaymentChannel.SEPA_DEBIT),
                    ChannelRule.of(
                            "^(VIR SEPA|VIR INST|VIREMENT SEPA|VIREMENT|VIR)\\b",
                            PaymentChannel.SEPA_TRANSFER),
                    ChannelRule.of("^(RETRAIT DAB|RETRAIT)\\b", PaymentChannel.ATM),
                    ChannelRule.of("^(REMISE CHQ|CHEQUE|CHQ)\\b", PaymentChannel.CHEQUE),
                    ChannelRule.of(
                            "^(COTISATION CARTE|COTISATION|FRAIS|COMMISSION|AGIOS|INTERETS)\\b",
                            PaymentChannel.FEE),
                    ChannelRule.of(
                            "^(PAIEMENT PAR CARTE|PAIEMENT CB|CARTE X?\\d{4}|CARTE|CB)\\b",
                            PaymentChannel.CARD),
                    ChannelRule.of("^(SQ|TST|PP|PAYPAL) ?\\*", PaymentChannel.CARD));

    /** Matches masked card-number tokens. */
    private static final Pattern CARD_MASK = Pattern.compile("^X\\d{3,4}$");

    /** Matches common numeric date formats. */
    private static final Pattern DATE_TOKEN =
            Pattern.compile("^\\d{1,2}[/.-]\\d{1,2}([/.-]\\d{2,4})?$");

    /** Matches long numeric or numeric-hyphen sequences. */
    private static final Pattern NUMBER_TOKEN = Pattern.compile("^\\d{3,}$|^[\\d-]{6,}$");

    /** Matches alphanumeric identifiers containing at least two digits. */
    private static final Pattern ID_TOKEN = Pattern.compile("^(?=(?:.*\\d){2})[A-Z0-9]{4,}$");

    private static final Set<String> MONTHS =
            Set.of(
                    "JANVIER",
                    "FEVRIER",
                    "MARS",
                    "AVRIL",
                    "MAI",
                    "JUIN",
                    "JUILLET",
                    "AOUT",
                    "SEPTEMBRE",
                    "OCTOBRE",
                    "NOVEMBRE",
                    "DECEMBRE",
                    "JANUARY",
                    "FEBRUARY",
                    "MARCH",
                    "APRIL",
                    "MAY",
                    "JUNE",
                    "JULY",
                    "AUGUST",
                    "SEPTEMBER",
                    "OCTOBER",
                    "NOVEMBER",
                    "DECEMBER");

    private static final Set<String> US_STATES =
            Set.of(
                    "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "DC", "FL", "GA", "HI", "ID",
                    "IL", "IN", "IA", "KS", "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO",
                    "MT", "NE", "NV", "NH", "NJ", "NM", "NY", "NC", "ND", "OH", "OK", "OR", "PA",
                    "RI", "SC", "SD", "TN", "TX", "UT", "VT", "VA", "WA", "WV", "WI", "WY");

    /** Small starter lexicon */
    private static final Set<String> CITIES =
            Set.of(
                    "PARIS",
                    "LYON",
                    "MARSEILLE",
                    "TOULOUSE",
                    "NICE",
                    "NANTES",
                    "STRASBOURG",
                    "MONTPELLIER",
                    "BORDEAUX",
                    "LILLE",
                    "RENNES",
                    "REIMS",
                    "GRENOBLE",
                    "DIJON",
                    "ANGERS",
                    "NIMES",
                    "ROUEN",
                    "CAEN",
                    "NANCY",
                    "BREST",
                    "TOURS",
                    "AMIENS",
                    "LIMOGES",
                    "METZ",
                    "ORLEANS",
                    "BESANCON",
                    "SAINT-HERBLAIN",
                    "SAINT-ETIENNE",
                    "VILLEURBANNE",
                    "LE HAVRE",
                    "AIX-EN-PROVENCE",
                    "AUXERRE",
                    "CINCINNATI",
                    "TALLINN",
                    "VITROLLES",
                    "SAN FRANCISCO",
                    "NEW YORK",
                    "LOS ANGELES",
                    "CHICAGO",
                    "HOUSTON",
                    "SEATTLE",
                    "AUSTIN",
                    "DENVER",
                    "BOSTON",
                    "MIAMI",
                    "ATLANTA",
                    "DALLAS",
                    "PORTLAND",
                    "SAN DIEGO",
                    "SAN JOSE",
                    "OAKLAND",
                    "BROOKLYN",
                    "LAS VEGAS",
                    "PHILADELPHIA",
                    "WASHINGTON");

    private static final Set<String> COUNTRY_CODES = Set.of("FR", "FRA", "US", "USA", "UK", "GB");

    /** Words that follow a city and describe the place, not the merchant. */
    private static final Set<String> LOCATION_TAIL =
            Set.of(
                    "PART-DIEU",
                    "LA",
                    "DEFENSE",
                    "FORUM",
                    "HALLES",
                    "GARE",
                    "AEROPORT",
                    "CENTRE",
                    "NORD",
                    "SUD",
                    "EST",
                    "OUEST",
                    "CEDEX",
                    "FR",
                    "FRA",
                    "US",
                    "USA",
                    "UK",
                    "GB");

    /** District numbers after a city: PARIS 15, LYON 3, PARIS 1ER. */
    private static final Pattern DISTRICT = Pattern.compile("^\\d{1,2}(ER|E|EME)?$");

    /** Normalizes a raw transaction descriptor into a standardized key and payment channel. */
    public NormalizedDescriptor normalize(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("description must not be null");
        }
        String text = clean(raw);
        PaymentChannel channel = PaymentChannel.UNKNOWN;
        for (ChannelRule rule : CHANNEL_RULES) {
            Matcher matcher = rule.pattern().matcher(text);
            if (matcher.find()) {
                channel = rule.channel();
                text = text.substring(matcher.end());
                break;
            }
        }
        List<String> tokens = tokenize(text);
        boolean changed = true;
        while (changed && tokens.size() > 1) {
            changed =
                    stripTrailingMonth(tokens)
                            | stripTrailingLocation(tokens); // non-short-circuit on purpose
        }
        String key = tokens.isEmpty() ? clean(raw) : String.join(" ", tokens);
        if (raw.isBlank()) {
            key = "";
        }
        return new NormalizedDescriptor(raw, truncate(key), channel);
    }

    /** Removes accents, standardizes casing and normalizes whitespace. */
    private static String clean(String raw) {
        String s = Normalizer.normalize(raw, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return s.toUpperCase(Locale.ROOT)
                .replaceAll("['\\u2018\\u2019\\u00B4`]", "")
                .replaceAll("[\\u00A0\\u2007\\u2009\\u202F\\s]+", " ")
                .trim();
    }

    /** Splits a descriptor into meaningful tokens, excluding known noise patterns. */
    private static List<String> tokenize(String text) {
        String[] parts = text.replaceAll("[*;,()\"#]", " ").trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < parts.length; i++) {
            String token = parts[i];
            if (token.isEmpty() || isNoise(token)) {
                continue;
            }
            if (token.equals("REF") && i + 1 < parts.length && parts[i + 1].matches(".*\\d.*")) {
                continue;
            }
            tokens.add(token);
        }
        return tokens;
    }

    /** Checks whether a token matches a known non-identifying pattern. */
    private static boolean isNoise(String token) {
        return CARD_MASK.matcher(token).matches()
                || DATE_TOKEN.matcher(token).matches()
                || NUMBER_TOKEN.matcher(token).matches()
                || ID_TOKEN.matcher(token).matches();
    }

    /** Removes a trailing month name from the descriptor tokens. */
    private static boolean stripTrailingMonth(List<String> tokens) {
        if (tokens.size() > 1 && MONTHS.contains(tokens.get(tokens.size() - 1))) {
            tokens.remove(tokens.size() - 1);
            return true;
        }
        return false;
    }

    /** Removes a recognized trailing city and optional US state code. */
    private static boolean stripTrailingLocation(List<String> tokens) {
        int n = tokens.size();
        if (n > 1 && COUNTRY_CODES.contains(tokens.get(n - 1))) {
            tokens.remove(n - 1);
            return true;
        }
        // A known city followed only by location words: PARIS 15, LYON PART-DIEU, PARIS FORUM
        // HALLES
        for (int start = 1; start < n; start++) {
            for (int length = 1; length <= 3 && start + length <= n; length++) {
                String city = String.join(" ", tokens.subList(start, start + length));
                if (CITIES.contains(city)
                        && tokens.subList(start + length, n).stream()
                                .allMatch(DescriptorNormalizer::isLocationTail)) {
                    removeLast(tokens, n - start);
                    return true;
                }
            }
        }
        // US style: CITY STATE
        if (n >= 3 && US_STATES.contains(tokens.get(n - 1))) {
            int cityLength = cityEndingAt(tokens, n - 1);
            if (cityLength > 0) {
                removeLast(tokens, cityLength + 1);
                return true;
            }
        }
        return false;
    }

    /** Checks whether a token is a location tail. */
    private static boolean isLocationTail(String token) {
        return LOCATION_TAIL.contains(token) || DISTRICT.matcher(token).matches();
    }

    /** Finds a known city ending at the given index, preserving at least one preceding token. */
    private static int cityEndingAt(List<String> tokens, int end) {
        for (int length = Math.min(3, end - 1); length >= 1; length--) {
            if (CITIES.contains(String.join(" ", tokens.subList(end - length, end)))) {
                return length;
            }
        }
        return 0;
    }

    /** Removes the specified number of trailing tokens. */
    private static void removeLast(List<String> tokens, int count) {
        tokens.subList(tokens.size() - count, tokens.size()).clear();
    }

    /** Truncates a normalized key to the maximum length without cutting a word when possible. */
    private static String truncate(String key) {
        if (key.length() <= MAX_KEY_LENGTH) {
            return key;
        }
        int cut = key.lastIndexOf(' ', MAX_KEY_LENGTH);
        return key.substring(0, cut > 0 ? cut : MAX_KEY_LENGTH);
    }
}
