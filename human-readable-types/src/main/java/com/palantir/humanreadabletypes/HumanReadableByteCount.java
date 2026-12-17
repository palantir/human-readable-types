/*
 * (c) Copyright 2018 Palantir Technologies Inc. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.palantir.humanreadabletypes;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.google.errorprone.annotations.DoNotCall;
import com.palantir.logsafe.Preconditions;
import com.palantir.logsafe.SafeArg;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A human-readable type for binary quantities.
 * <p>
 * Parses non-negative whole numbers with an optional case-insensitive unit suffix. A number without a suffix is
 * interpreted as bytes. The supported binary suffixes are {@code Ki} and {@code KiB}, {@code Mi} and {@code MiB},
 * {@code Gi} and {@code GiB}, {@code Ti} and {@code TiB}, and {@code Pi} and {@code PiB}. The suffix can follow the
 * number directly or after a space. Full unit names are accepted in either singular or plural form, and legacy
 * abbreviations such as {@code m} and {@code mb} use the same binary units.
 * <p>
 * All {@code equal}, {@code compareTo} and {@code hashCode} implementations assume normalized values, i.e. they work
 * off of the total number of bytes. Therefore, {@code 1024 bytes} would be equivalent to {@code 1 kibibyte}.
 *
 * @see <a href="https://physics.nist.gov/cuu/Units/binary.html">NIST's Prefixes for Binary Multiples</a>
 */
public final class HumanReadableByteCount implements Comparable<HumanReadableByteCount>, Serializable {
    /**
     * Serialization version.
     */
    private static final long serialVersionUID = -1847327625440651894L;

    /**
     * The pattern for parsing byte strings.
     */
    private static final Pattern BYTE_COUNT_PATTERN = Pattern.compile("([0-9]+)\\s?([a-rt-z]+)?s?");

    private static final Map<String, ByteUnit> SUFFIXES = createSuffixes();

    private static Map<String, ByteUnit> createSuffixes() {
        Map<String, ByteUnit> suffixes = new HashMap<>();
        suffixes.put("b", ByteUnit.BYTE);
        suffixes.put("byte", ByteUnit.BYTE);
        suffixes.put("k", ByteUnit.KiB);
        suffixes.put("kb", ByteUnit.KiB);
        suffixes.put("ki", ByteUnit.KiB);
        suffixes.put("kib", ByteUnit.KiB);
        suffixes.put("kibibyte", ByteUnit.KiB);
        suffixes.put("m", ByteUnit.MiB);
        suffixes.put("mb", ByteUnit.MiB);
        suffixes.put("mi", ByteUnit.MiB);
        suffixes.put("mib", ByteUnit.MiB);
        // Required for backwards compatibility. "mibibyte" isn't a real unit
        suffixes.put("mibibyte", ByteUnit.MiB);
        suffixes.put("mebibyte", ByteUnit.MiB);
        suffixes.put("g", ByteUnit.GiB);
        suffixes.put("gb", ByteUnit.GiB);
        suffixes.put("gi", ByteUnit.GiB);
        suffixes.put("gib", ByteUnit.GiB);
        suffixes.put("gibibyte", ByteUnit.GiB);
        suffixes.put("t", ByteUnit.TiB);
        suffixes.put("tb", ByteUnit.TiB);
        suffixes.put("ti", ByteUnit.TiB);
        suffixes.put("tib", ByteUnit.TiB);
        suffixes.put("tebibyte", ByteUnit.TiB);
        suffixes.put("p", ByteUnit.PiB);
        suffixes.put("pb", ByteUnit.PiB);
        suffixes.put("pi", ByteUnit.PiB);
        suffixes.put("pib", ByteUnit.PiB);
        suffixes.put("pebibyte", ByteUnit.PiB);
        return suffixes;
    }

    private final long size;
    private final ByteUnit unit;

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#BYTE}.
     *
     * @param size the number of bytes
     */
    public static HumanReadableByteCount bytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.BYTE);
    }

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#KiB}.
     *
     * @param size the number of kibibytes
     */
    public static HumanReadableByteCount kibibytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.KiB);
    }

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#MiB}.
     *
     * @param size the number of mebibytes
     */
    public static HumanReadableByteCount mebibytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.MiB);
    }

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#GiB}.
     *
     * @param size the number of gibibytes
     */
    public static HumanReadableByteCount gibibytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.GiB);
    }

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#TiB}.
     *
     * @param size the number of tebibytes
     */
    public static HumanReadableByteCount tebibytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.TiB);
    }

    /**
     * Obtains a new {@link HumanReadableByteCount} using {@link ByteUnit#PiB}.
     *
     * @param size the number of pebibytes
     */
    public static HumanReadableByteCount pebibytes(long size) {
        return new HumanReadableByteCount(size, ByteUnit.PiB);
    }

    /**
     * Constructs a new {@link HumanReadableByteCount} from the provided string representation.
     *
     * @param byteCount the string representation of this byte string
     * @return the parsed {@link HumanReadableByteCount}
     * @throws IllegalArgumentException if the provided byte string is invalid
     * @throws NumberFormatException if the provided size cannot be parsed
     */
    @JsonCreator
    public static HumanReadableByteCount valueOf(String byteCount) {
        String lower = byteCount.toLowerCase(Locale.ROOT).trim();

        try {
            Matcher matcher = BYTE_COUNT_PATTERN.matcher(lower);

            Preconditions.checkArgument(matcher.matches(), "Invalid byte string", SafeArg.of("byteCount", byteCount));

            long size = Long.parseLong(matcher.group(1));
            String suffix = matcher.group(2);

            if (suffix != null && !SUFFIXES.containsKey(suffix)) {
                throw new IllegalArgumentException("Invalid byte string: " + byteCount + ". Wrong byte unit");
            }

            return new HumanReadableByteCount(size, suffix != null ? SUFFIXES.get(suffix) : ByteUnit.BYTE);

        } catch (NumberFormatException e) {
            String byteError = "Size must be specified as bytes (b), "
                    + "kibibytes (k), mebibytes (m), gibibytes (g), tebibytes (t), or pebibytes(p). "
                    + "E.g. 50b, 100k, or 250m.";

            throw new NumberFormatException(byteError + "\n" + e.getMessage());
        }
    }

    private HumanReadableByteCount(long size, ByteUnit unit) {
        this.size = size;
        this.unit = Preconditions.checkNotNull(unit, "unit must not be null");
    }

    /**
     * Reads the value of this {@link HumanReadableByteCount} as a tuple of quantity and unit.
     * Unlike {@link #getSize()}, this API is meant to make it obvious that the data is only meaningful
     * when both pieces are used together.
     *
     * @param <T> Result type.
     */
    @FunctionalInterface
    public interface SizeFunction<T> {

        /**
         * A method allowing the raw quantity and unit values to be interpreted into a more specific type.
         *
         * @param quantity Raw number of the given {@code unit}
         * @param unit Unit which the {@code quantity represents}
         * @return A representation of the byte-count value
         */
        T apply(long quantity, ByteUnit unit);
    }

    /**
     * Provides the value of this {@link HumanReadableByteCount} as a tuple of quantity and unit to the
     * {@link SizeFunction}.
     *
     * @param <T> Result type.
     */
    public <T> T map(SizeFunction<T> function) {
        Preconditions.checkNotNull(function, "function must not be null");
        return Preconditions.checkNotNull(function.apply(size, unit), "result must not be null");
    }

    /**
     * The size of this byte string in {@link HumanReadableByteCount.ByteUnit binary units}.
     *
     * @deprecated in favor of {@link #map(SizeFunction)} which is harder to misuse.
     */
    @DoNotCall
    @Deprecated
    public long getSize() {
        return size;
    }

    /**
     * The {@link ByteUnit binary unit} of this byte string.
     *
     * @deprecated in favor of {@link #map(SizeFunction)} which is harder to misuse.
     */
    @DoNotCall
    @Deprecated
    public ByteUnit getUnit() {
        return unit;
    }

    /**
     * The total number of bytes represented by this byte string.
     */
    public long toBytes() {
        return unit.toBytes(size);
    }

    /**
     * Compares this byte string to the specified {@code HumanReadableByteCount}.
     * <p>
     * The comparison is based on the total number of bytes.
     * It is "consistent with equals", as defined by {@link Comparable}.
     *
     * @param otherByteCount  the other byte string to compare to, not null
     * @return the comparator value, negative if less, positive if greater
     */
    @Override
    public int compareTo(HumanReadableByteCount otherByteCount) {
        if (unit == otherByteCount.unit) {
            return Long.compare(size, otherByteCount.size);
        }
        return Long.compare(toBytes(), otherByteCount.toBytes());
    }

    /**
     * Checks if this byte string is equal to the specified {@code HumanReadableByteCount}.
     * <p>
     * The comparison is based on the total number of bytes.
     *
     * @param otherByteCount  the other byte string, null returns false
     * @return true if the other byte string is equal to this one
     */
    @Override
    public boolean equals(Object otherByteCount) {
        if (this == otherByteCount) {
            return true;
        }
        if ((otherByteCount == null) || (getClass() != otherByteCount.getClass())) {
            return false;
        }
        final HumanReadableByteCount other = (HumanReadableByteCount) otherByteCount;
        if (unit == other.unit) {
            return size == other.size;
        }
        return toBytes() == other.toBytes();
    }

    /**
     * A hash code for this byte string.
     *
     * @return a suitable hash code
     */
    @Override
    public int hashCode() {
        long bytes = toBytes();
        return (int) (bytes ^ (bytes >>> 32));
    }

    /**
     * A human-readable string representation of this byte string.
     *
     * @return a human-readable string representation of this byte string, not null
     */
    @Override
    @JsonValue
    public String toString() {
        String units = unit.toString().toLowerCase(Locale.ENGLISH);
        if (size == 1) {
            units = units.substring(0, units.length() - 1);
        }
        return Long.toString(size) + ' ' + units;
    }

    public enum ByteUnit {
        BYTE(1, "bytes"),
        KiB(1024L, "kibibytes"),
        MiB((long) Math.pow(1024.0, 2.0), "mebibytes"),
        GiB((long) Math.pow(1024.0, 3.0), "gibibytes"),
        TiB((long) Math.pow(1024.0, 4.0), "tebibytes"),
        PiB((long) Math.pow(1024.0, 5.0), "pebibytes");

        private final long multiplier;
        private final String suffix;

        ByteUnit(long multiplier, String suffix) {
            this.multiplier = multiplier;
            this.suffix = suffix;
        }

        public long toBytes(long sizeValue) {
            Preconditions.checkArgument(
                    sizeValue >= 0, "Negative size value. Size must be positive", SafeArg.of("size", sizeValue));
            return sizeValue * multiplier;
        }

        @Override
        public String toString() {
            return suffix;
        }
    }
}
