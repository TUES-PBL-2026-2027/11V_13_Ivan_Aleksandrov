package com.intermond.infrastructure.zeron;

import com.intermond.domain.ZeronGroup;
import com.intermond.domain.ZeronTable;
import com.intermond.port.ZeronGateway;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.IntStream;
import org.springframework.stereotype.Component;

/** Stands in for Zeron with the real menu and made-up numbers, until we have access to its API. */
@Component
class MockZeronGateway implements ZeronGateway {

    private static final List<ZeronGroup> MENU = List.of(
            new ZeronGroup("Справки", List.of(
                    reports("Счетоводство", "Синтетична ОВ", "Аналитична ОВ", "Аналитична главна книга",
                            "Карта на сметка", "Опис на счетоводни записи", "Счетоводна и данъчна инвентарна книга"),
                    reports("Вземания и задължения", "Вземания от клиенти", "Задължения към доставчици"),
                    reports("Документи", "Опис на документи", "Опис на ДДС протоколи"),
                    reports("Склад и артикули", "Текущи наличности", "Наличности към дата", "Карта на артикул",
                            "Продажби и печалба"),
                    reports("Транспорт и автопарк", "Резултат по камиони", "Километри по камиони",
                            "Превозени товари", "Транспортни разходи", "Разходи по автомобилите",
                            "Наличности от гориво", "Следващи обслужвания", "Приключени поръчки за транспорт"),
                    reports("Дълготрайни активи, разходни центрове, BI", "Операции с ДА", "Разходни центрове",
                            "BI анализ по месец")), List.of()),
            new ZeronGroup("Справочни данни", List.of(
                    reports("Контрагенти", "Контрагенти", "Контакти"),
                    reports("Артикули", "Артикули", "Складове"),
                    reports("Автопарк и ресурси", "Автомобили", "Оборудване"),
                    reports("Организация", "Сметки", "Разходни центрове", "Служители", "Потребители")), List.of()));

    @Override
    public List<ZeronGroup> menu() {
        return MENU;
    }

    /** The same report shows the same numbers every time. */
    @Override
    public ZeronTable report(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        Random random = new Random(path.hashCode());
        List<List<String>> rows = IntStream.rangeClosed(1, 5).mapToObj(i -> List.of(
                "%03d".formatted(i),
                name + ", позиция " + i,
                String.format(Locale.ROOT, "%.2f", random.nextInt(100, 100_000) / 100.0),
                "2026-%02d-%02d".formatted(random.nextInt(1, 13), random.nextInt(1, 29)))).toList();
        return new ZeronTable(name, List.of("Код", "Наименование", "Стойност", "Дата"), rows);
    }

    private static ZeronGroup reports(String name, String... reports) {
        return new ZeronGroup(name, List.of(), List.of(reports));
    }
}
