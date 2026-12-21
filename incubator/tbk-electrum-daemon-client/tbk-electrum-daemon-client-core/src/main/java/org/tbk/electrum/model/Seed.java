package org.tbk.electrum.model;

import lombok.Builder;
import lombok.Singular;
import lombok.ToString;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class Seed {

    public static Seed fromPhrase(String phrase) {
        return Seed.builder()
                .words(List.of(phrase.split(" ")))
                .build();
    }

    @ToString.Exclude
    @Singular("addWord")
    List<String> words;

    public String getPhrase() {
        return String.join(" ", words);
    }
}
