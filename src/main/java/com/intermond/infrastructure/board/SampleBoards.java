package com.intermond.infrastructure.board;

import com.intermond.domain.Board;
import com.intermond.port.LoadBoard;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Stands in for the three boards until we have their accounts and API contracts. */
@Configuration(proxyBeanMethods = false)
class SampleBoards {

    @Bean
    LoadBoard timocomBoard() {
        return new SampleBoard(Board.TIMOCOM, 1);
    }

    @Bean
    LoadBoard transEuBoard() {
        return new SampleBoard(Board.TRANS_EU, 2);
    }

    @Bean
    LoadBoard speditorNetBoard() {
        return new SampleBoard(Board.SPEDITOR_NET, 3);
    }
}
