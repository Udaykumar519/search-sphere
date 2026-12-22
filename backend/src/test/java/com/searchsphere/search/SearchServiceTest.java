package com.searchsphere.search;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class SearchServiceTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Trail SHOES        | trail shoes
            27-inch monitor    | 27 inch monitor
            chef's knife 3.5   | chef's knife 3.5
            shoes AND -boots   | shoes and boots
            brand:Northpeak    | brand northpeak
            {!func}price       | func price
            Café Müller        | café müller
            '!!! . *:*'        | ''
            """)
    void keepsOnlyWordsAndNumbers(String typed, String expected) {
        assertThat(SearchService.toWords(typed)).isEqualTo(expected);
    }
}
