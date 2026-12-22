package com.intermond.infrastructure.graph;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.intermond.domain.DriveChanges;
import com.intermond.domain.DriveItem;
import com.intermond.port.DriveClient;
import com.intermond.port.FileUnavailableException;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class GraphDriveClient implements DriveClient {

    record Page(List<Item> value, @JsonProperty("@odata.nextLink") URI nextLink,
            @JsonProperty("@odata.deltaLink") String deltaLink) {
    }

    /** Graph marks what an item is by which of these objects is present: folders have neither. */
    record Item(String id, String name, String webUrl, Long size, OffsetDateTime lastModifiedDateTime,
            Map<String, Object> file, Map<String, Object> deleted) {

        boolean isFileOrDeleted() {
            return file != null || deleted != null;
        }

        DriveItem toDriveItem() {
            return new DriveItem(id, name, webUrl, size == null ? 0 : size, lastModifiedDateTime, deleted != null);
        }
    }

    private final GraphApi graph;

    GraphDriveClient(GraphApi graph) {
        this.graph = graph;
    }

    @Override
    public DriveChanges changes(String entraOid, String deltaLink) {
        RestClient http = graph.as(entraOid);
        try {
            Page page = deltaLink == null
                    ? http.get().uri("/me/drive/root/delta").retrieve().body(Page.class)
                    : page(http, URI.create(deltaLink));
            List<DriveItem> items = new ArrayList<>();
            addFiles(page, items);
            while (page.nextLink() != null) {
                page = page(http, page.nextLink());
                addFiles(page, items);
            }
            return new DriveChanges(items, page.deltaLink());
        } catch (HttpClientErrorException.Gone e) {
            if (deltaLink == null) {
                throw e;
            }
            return changes(entraOid, null); // the saved link expired, so Graph wants a full listing
        }
    }

    /** Graph answers with a redirect to a pre-authorised link on another host. */
    @Override
    public byte[] content(String entraOid, String itemId) {
        try {
            ResponseEntity<byte[]> response = graph.as(entraOid).get().uri("/me/drive/items/{id}/content", itemId)
                    .retrieve().toEntity(byte[].class);
            URI download = response.getHeaders().getLocation();
            byte[] content = download == null ? response.getBody()
                    : graph.anonymous().get().uri(download).retrieve().body(byte[].class);
            return content == null ? new byte[0] : content;
        } catch (RestClientException e) {
            throw new FileUnavailableException(e);
        }
    }

    private static Page page(RestClient http, URI link) {
        return http.get().uri(link).retrieve().body(Page.class);
    }

    private static void addFiles(Page page, List<DriveItem> items) {
        page.value().stream().filter(Item::isFileOrDeleted).map(Item::toDriveItem).forEach(items::add);
    }
}
