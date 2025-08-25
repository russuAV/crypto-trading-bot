package com.github.russuav.cryptotradingbot.service.watchlist;

import com.github.russuav.cryptotradingbot.config.EnvConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.HashSet;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class WatchlistStorageService {
    private static final String FILE_PATH = EnvConfig.FILE_PATH;

    public Map<String, Set<Double>> loadWatchlistFromFile() {
        Map<String, Set<Double>> result = new ConcurrentHashMap<>();
        File file = new File(FILE_PATH);
        if (!file.exists()) {
            log.warn("📭 Watchlist-файл не найден, загружаем пустой список");
            return result;
        }

        try (Scanner scanner = new Scanner(file)) {
            while (scanner.hasNextLine()) {
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) continue;

                String[] parts = line.split("\\s+");
                if (parts.length != 2) continue;

                String symbol = parts[0].toUpperCase();
                double price = Double.parseDouble(parts[1]);
                result.computeIfAbsent(symbol, k -> new HashSet<>()).add(price);
            }
            log.info("📂 Загружено тикеров из файла: " + result.size());
        } catch (Exception e) {
            log.warn("⚠️ Ошибка при чтении watchlist: " + e.getMessage());
            e.printStackTrace();
        }
        return result;
    }

    public void saveWatchlistToFile(Map<String, Set<Double>> trackedLevels) {
        try (PrintWriter out = new PrintWriter(new FileWriter(FILE_PATH))) {
            for (Map.Entry<String, Set<Double>> entry : trackedLevels.entrySet()) {
                for (Double level : entry.getValue()) {
                    out.println(entry.getKey() + " " + level);
                }
            }
            log.info("💾 Список отслеживания сохранён");
        } catch (IOException e) {
            log.warn("❌ Ошибка при сохранении watchlist: " + e.getMessage());
            e.printStackTrace();
        }
    }
}