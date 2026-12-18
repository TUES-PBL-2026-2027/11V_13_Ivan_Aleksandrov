package com.intermond.repository;

import com.intermond.domain.Invoice;
import org.springframework.data.repository.Repository;

public interface InvoiceRepository extends Repository<Invoice, Integer> {

    Invoice save(Invoice invoice);
}
