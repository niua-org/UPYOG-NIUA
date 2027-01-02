package org.egov.user.persistence.repository;

import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class FileStoreRepositoryTest {

    private static final String FILE_STORE_HOST = "http://host";
    private static final String FILE_STORE_PATH = "/path";

    @Mock
    private RestTemplate restTemplate;

    private FileStoreRepository fileStoreRepository;

    @BeforeEach
    void setUp() {
        fileStoreRepository = new FileStoreRepository(restTemplate, FILE_STORE_HOST, FILE_STORE_PATH);
    }

    @Test
    void test_should_geturl_by_fileStoreId() throws Exception {
        Map<String, String> expectedFileStoreUrls = new HashMap<>();
        expectedFileStoreUrls.put("key", "value");
        when(restTemplate.getForObject(any(String.class), eq(Map.class))).thenReturn(expectedFileStoreUrls);

        List<String> list = new ArrayList<>();
        list.add("key");
        Map<String, String> fileStoreUrl = fileStoreRepository.getUrlByFileStoreId("default", list);

        assertEquals("value", fileStoreUrl.get("key"));
    }

//    @Test
    void test_should_return_null_ifurllist_isempty() {
        Map<String, String> expectedFileStoreUrls = new HashMap<String, String>();
        when(restTemplate.getForObject(any(String.class), eq(Map.class))).thenReturn(expectedFileStoreUrls);
        Map<String, String> fileStoreUrl = null;
        try {
            List<String> list = new ArrayList<String>();
            list.add("key");
            fileStoreUrl = fileStoreRepository.getUrlByFileStoreId("default", list);
        } catch (Exception e) {
            // Test stub: exception not expected in this path
            e.printStackTrace();
        }

        org.junit.jupiter.api.Assertions.assertNull(fileStoreUrl);
    }

//    @Test
    void test_should_return_null_ifurllist_null() {
        when(restTemplate.getForObject(any(String.class), eq(Map.class))).thenReturn(null);
        Map<String, String> fileStoreUrl = null;
        try {
            List<String> list = new ArrayList<String>();
            list.add("key");
            fileStoreUrl = fileStoreRepository.getUrlByFileStoreId("default", list);
        } catch (Exception e) {
            // Test stub: exception not expected in this path
            e.printStackTrace();
        }

        org.junit.jupiter.api.Assertions.assertNull(fileStoreUrl);
    }

//    @Test(expected = RuntimeException.class)
    void test_should_throwexception_restcallfails() throws Exception {
        when(restTemplate.getForObject(any(String.class), eq(Map.class))).thenThrow(new RuntimeException());
        Map<String, String> fileStoreUrl = null;
        List<String> list = new ArrayList<String>();
        list.add("key");
        fileStoreUrl = fileStoreRepository.getUrlByFileStoreId("default", list);
        org.junit.jupiter.api.Assertions.assertNull(fileStoreUrl);
    }

}