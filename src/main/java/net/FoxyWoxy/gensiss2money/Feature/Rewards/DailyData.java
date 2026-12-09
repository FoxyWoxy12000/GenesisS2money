package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Saved per player: the date (yyyy-mm-dd) of the last claim and the streak that claim reached. */
public record DailyData(String lastClaim, int streak) {
    public static final Codec<DailyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("last").forGetter(DailyData::lastClaim),
            Codec.INT.fieldOf("streak").forGetter(DailyData::streak)
    ).apply(i, DailyData::new));

    public static final DailyData NONE = new DailyData("", 0);
}
