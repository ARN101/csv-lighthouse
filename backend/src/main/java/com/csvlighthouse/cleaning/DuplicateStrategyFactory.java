package com.csvlighthouse.cleaning;

import com.csvlighthouse.common.exceptions.BadRequestException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Factory pattern: turns the enum from the request into the right strategy. Spring injects all strategies. */
@Component
public class DuplicateStrategyFactory {

    private final Map<DuplicateKey, DuplicateKeyStrategy> strategies = new EnumMap<>(DuplicateKey.class);

    public DuplicateStrategyFactory(List<DuplicateKeyStrategy> all) {
        all.forEach(s -> strategies.put(s.key(), s));
    }

    public DuplicateKeyStrategy of(DuplicateKey key) {
        DuplicateKeyStrategy strategy = strategies.get(key);
        if (strategy == null) {
            throw new BadRequestException("Unsupported duplicate key: " + key);
        }
        return strategy;
    }
}
