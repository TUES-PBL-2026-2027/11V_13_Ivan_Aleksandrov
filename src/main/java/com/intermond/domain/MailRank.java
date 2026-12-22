package com.intermond.domain;

/** How urgently one email needs a reply. Index is its position in the ranked list, rank 1 is most urgent. */
public record MailRank(int index, int rank, String reason) {
}
