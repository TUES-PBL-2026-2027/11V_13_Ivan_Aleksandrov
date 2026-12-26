package com.intermond.port;

import com.intermond.domain.BoardOffer;
import com.intermond.domain.BoardSearch;
import java.util.List;

/** One freight exchange. Implementations call it over its API. */
public interface LoadBoard {

    List<BoardOffer> search(BoardSearch search);
}
