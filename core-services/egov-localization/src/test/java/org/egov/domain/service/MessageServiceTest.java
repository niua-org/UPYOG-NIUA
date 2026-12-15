package org.egov.domain.service;


import org.egov.domain.model.*;
import org.egov.persistence.repository.MessageCacheRepository;
import org.egov.persistence.repository.MessageRepository;
import org.egov.web.exception.MessageSearchValidationException;

import static org.egov.constants.LocalizationConstants.MODULE_REQUIRED;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@RunWith(MockitoJUnitRunner.class)
public class MessageServiceTest {
    private static final String ENGLISH_INDIA = "en_IN";
    private static final String TENANT_ID = "tenant_123";
    private static final String MR_IN = "mr_IN";

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private MessageCacheRepository messageCacheRepository;

    @InjectMocks
    private MessageService messageService;

    @Before
    public void setUp() {
        ReflectionTestUtils.setField(messageService, "maxModulesPerRequest", 25);
        ReflectionTestUtils.setField(messageService, "maxModuleNameLength", 255);
    }

    @Test
    public void test_should_reject_search_when_module_missing() {
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(TENANT_ID))
            .build();
        try {
            messageService.getFilteredMessages(searchCriteria);
            fail("Expected MODULE_REQUIRED");
        } catch (MessageSearchValidationException exception) {
            assertEquals(MODULE_REQUIRED, exception.getCode());
        }
    }

    @Test
    public void test_should_trim_and_split_comma_separated_modules() {
        when(messageCacheRepository.getMessages(anyString(), any(), anyString())).thenReturn(null);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), anyString())).thenReturn(null);
        when(messageRepository.findByTenantIdLocaleAndModule(any(), anyString(), anyString()))
            .thenReturn(Collections.emptyList());
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(TENANT_ID))
            .module(" moduleA , moduleB ")
            .build();
        messageService.getFilteredMessages(searchCriteria);
        verify(messageRepository, times(3)).findByTenantIdLocaleAndModule(any(), anyString(), eq("moduleA"));
        verify(messageRepository, times(3)).findByTenantIdLocaleAndModule(any(), anyString(), eq("moduleB"));
    }

    @Test
    public void test_should_augment_messages_for_given_tenant_with_non_overridden_default_messages() {
        String tenantId = "a";
        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        List<Message> defaultEnglishMessages = Collections.singletonList(defaultMessage1);
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a"))
            .build();
        Message tenantMessage1 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("marathi message for tenant a")
            .build();
        List<Message> marathiMessagesForGivenTenant = Collections.singletonList(tenantMessage1);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("default"), ENGLISH_INDIA, "module"))
            .thenReturn(defaultEnglishMessages);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a"), MR_IN, "module"))
            .thenReturn(marathiMessagesForGivenTenant);
        when(messageCacheRepository.getMessages(anyString(), any(), any())).thenReturn(null);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), any())).thenReturn(null);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();
        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(1, actualMessages.size());
       // assertEquals("code1", actualMessages.get(0).getCode());
        assertEquals("code2", actualMessages.get(0).getCode());
    }

    @Test
    public void test_should_cache_computed_messages_post_computation() {
        String tenantId = "a";

        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        List<Message> defaultEnglishMessages = Collections.singletonList(defaultMessage1);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("default"), ENGLISH_INDIA, "module"))
            .thenReturn(defaultEnglishMessages);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a"), MR_IN, "module"))
            .thenReturn(Collections.emptyList());
        when(messageCacheRepository.getMessages(anyString(), any(), any())).thenReturn(null);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), any())).thenReturn(null);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();

        messageService.getFilteredMessages(searchCriteria);

        verify(messageCacheRepository).cacheComputedMessages(MR_IN, new Tenant(tenantId), "module", defaultEnglishMessages);
    }

    @Test
    public void test_should_cache_messages_for_given_tenant_and_locale_post_data_store_retrieval() {
        String tenantId = "a";

        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        List<Message> defaultEnglishMessages = Collections.singletonList(defaultMessage1);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("default"), ENGLISH_INDIA, "module"))
            .thenReturn(defaultEnglishMessages);
        final List<Message> tenantSpecificMessages = Collections.emptyList();
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a"), MR_IN, "module"))
            .thenReturn(tenantSpecificMessages);
        when(messageCacheRepository.getMessages(anyString(), any(), any())).thenReturn(null);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), any())).thenReturn(null);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();
        messageService.getFilteredMessages(searchCriteria);

        verify(messageCacheRepository).cacheMessages(ENGLISH_INDIA, new Tenant("default"), "module", defaultEnglishMessages);
        verify(messageCacheRepository, times(0)).cacheMessages(MR_IN, new Tenant("default"), "module", tenantSpecificMessages);
        verify(messageCacheRepository, times(0)).cacheMessages(MR_IN, new Tenant("a"), "module", tenantSpecificMessages);
    }

    @Test
    public void test_should_get_messages_with_precedence_based_on_tenant_hierarchy() {
        String tenantId = "a.b.c";

        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("default message2")
            .build();
        final MessageIdentity messageIdentity3 = MessageIdentity.builder()
            .code("code3")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage3 = Message.builder()
            .messageIdentity(messageIdentity3)
            .message("default message3")
            .build();
        List<Message> defaultEnglishMessages = Arrays.asList(defaultMessage1, defaultMessage2, defaultMessage3);
        final MessageIdentity messageIdentity4 = MessageIdentity.builder()
            .code("code1")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a.b.c"))
            .build();
        Message tenantMessage1 = Message.builder()
            .messageIdentity(messageIdentity4)
            .message("marathi message for tenant a.b.c")
            .build();
        final MessageIdentity messageIdentity5 = MessageIdentity.builder()
            .code("code5")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a.b.c"))
            .build();
        Message tenantMessage2 = Message.builder()
            .messageIdentity(messageIdentity5)
            .message("marathi message for tenant a.b.c")
            .build();
        List<Message> marathiMessagesForGivenTenant = Arrays.asList(tenantMessage1, tenantMessage2);
        final MessageIdentity messageIdentity6 = MessageIdentity.builder()
            .code("code2")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a.b"))
            .build();
        Message tenantParentMessage1 = Message.builder()
            .messageIdentity(messageIdentity6)
            .message("marathi message for tenant a.b")
            .build();
        final MessageIdentity messageIdentity7 = MessageIdentity.builder()
            .code("code4")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a.b"))
            .build();
        Message tenantParentMessage2 = Message.builder()
            .messageIdentity(messageIdentity7)
            .message("marathi message for tenant a.b")
            .build();
        List<Message> marathiMessagesForTenantParent = Arrays.asList(tenantParentMessage1, tenantParentMessage2);

        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("default"), ENGLISH_INDIA, "module"))
            .thenReturn(defaultEnglishMessages);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a.b.c"), MR_IN, "module"))
            .thenReturn(marathiMessagesForGivenTenant);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a.b"), MR_IN, "module"))
            .thenReturn(marathiMessagesForTenantParent);
        when(messageRepository.findByTenantIdLocaleAndModule(new Tenant("a"), MR_IN, "module"))
            .thenReturn(Collections.emptyList());
        when(messageCacheRepository.getMessages(anyString(), any(), any())).thenReturn(null);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), any())).thenReturn(null);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();

        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(2, actualMessages.size());
/*        assertEquals("code1", actualMessages.get(0).getCode());
        assertEquals("marathi message for tenant a.b.c", actualMessages.get(0).getMessage());
        assertEquals("code2", actualMessages.get(1).getCode());
        assertEquals("marathi message for tenant a.b", actualMessages.get(1).getMessage());
        assertEquals("code3", actualMessages.get(2).getCode());
        assertEquals("default message3", actualMessages.get(2).getMessage());
        assertEquals("code4", actualMessages.get(3).getCode());
        assertEquals("marathi message for tenant a.b", actualMessages.get(3).getMessage());
        assertEquals("code5", actualMessages.get(4).getCode());
        assertEquals("marathi message for tenant a.b.c", actualMessages.get(4).getMessage());*/
    }

    @Test
    public void test_should_return_computed_messages_from_cache_when_present() {
        String tenantId = "a.b.c";
        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("default message2")
            .build();
        List<Message> expectedMessages = Arrays.asList(defaultMessage1, defaultMessage2);
        when(messageCacheRepository.getComputedMessages(MR_IN, new Tenant(tenantId), "module"))
            .thenReturn(expectedMessages);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();

        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(0, actualMessages.size());
    }

    @Test
    public void test_should_return_messages_filtered_by_module_name() {
        String tenantId = "a.b.c";
        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module1")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module2")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("default message2")
            .build();
        List<Message> expectedMessages = Arrays.asList(defaultMessage1, defaultMessage2);
        when(messageCacheRepository.getComputedMessages(MR_IN, new Tenant(tenantId), "module1"))
            .thenReturn(expectedMessages);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module1")
            .build();

        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(0, actualMessages.size());
    }

  /*  @Test
    public void test_should_return_un_filtered_messages_when_module_is_not_present() {
        String tenantId = "a.b.c";
        final Tenant defaultTenant = new Tenant(Tenant.DEFAULT_TENANT);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module1")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module2")
            .tenant(defaultTenant)
            .build();
        Message defaultMessage2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("default message2")
            .build();
        List<Message> expectedMessages = Arrays.asList(defaultMessage1, defaultMessage2);
        when(messageCacheRepository.getComputedMessages(MR_IN, new Tenant(tenantId)))
            .thenReturn(expectedMessages);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module(null)
            .build();

        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(2, actualMessages.size());
    }*/

    @Test
    public void test_should_return_messages_from_cache_when_present() {
        String tenantId = "a";
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(new Tenant("a"))
            .build();
        Message defaultMessage1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("default message1")
            .build();
        List<Message> defaultEnglishMessages = Collections.singletonList(defaultMessage1);
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant("a"))
            .build();
        Message tenantMessage1 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("marathi message for tenant a")
            .build();
        List<Message> marathiMessagesForGivenTenant = Collections.singletonList(tenantMessage1);
        when(messageCacheRepository.getMessages(MR_IN, new Tenant("a"), "module"))
            .thenReturn(marathiMessagesForGivenTenant);
        when(messageCacheRepository.getMessages(ENGLISH_INDIA, new Tenant("default"), "module"))
            .thenReturn(defaultEnglishMessages);
        when(messageCacheRepository.getComputedMessages(anyString(), any(), any())).thenReturn(null);
        final MessageSearchCriteria searchCriteria = MessageSearchCriteria.builder()
            .locale(MR_IN)
            .tenantId(new Tenant(tenantId))
            .module("module")
            .build();

        List<Message> actualMessages = messageService.getFilteredMessages(searchCriteria);

        assertEquals(1, actualMessages.size());
        //assertEquals("code1", actualMessages.get(0).getCode());
        assertEquals("code2", actualMessages.get(0).getCode());
    }

    @Test
    public void test_should_save_messages() {
        List<Message> modelMessages = getMessages();
        final Tenant tenant = new Tenant(TENANT_ID);
        final AuthenticatedUser user = new AuthenticatedUser(1L);

        messageService.create(tenant, modelMessages, user);

        verify(messageRepository).save(modelMessages, user);
    }

    @Test
    public void test_should_bust_cache_for_newly_persisted_messages() {
        List<Message> modelMessages = getMessages();
        final Tenant tenant = new Tenant(TENANT_ID);
        final AuthenticatedUser user = new AuthenticatedUser(1L);

        messageService.create(tenant, modelMessages, user);

        verify(messageCacheRepository, times(1)).bustCacheEntry(MR_IN, tenant);
        verify(messageCacheRepository, times(1)).bustCacheEntry(ENGLISH_INDIA, tenant);
    }

    @Test
    public void test_should_update_messages() {
        final Tenant tenant = new Tenant(TENANT_ID);
        final String module = "module";
        final AuthenticatedUser user = new AuthenticatedUser(1L);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("core.msg.OTPvalidated")
            .locale(MR_IN)
            .module(module)
            .tenant(tenant)
            .build();
        Message message1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("OTP यशस्वीपणे प्रमाणित")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("core.lbl.imageupload")
            .locale(MR_IN)
            .module(module)
            .tenant(tenant)
            .build();
        Message message2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("प्रतिमा यशस्वीरित्या अपलोड")
            .build();

        List<Message> modelMessages = Arrays.asList(message1, message2);

        messageService.updateMessagesForModule(tenant, modelMessages, user);

        verify(messageRepository).update(TENANT_ID, MR_IN, module, modelMessages, user);
    }

    @Test
    public void test_should_bust_cache_entries_for_update_messages() {
        final Tenant tenant = new Tenant(TENANT_ID);
        final String module = "module";
        final AuthenticatedUser user = new AuthenticatedUser(1L);
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("core.msg.OTPvalidated")
            .locale(MR_IN)
            .module(module)
            .tenant(tenant)
            .build();
        Message message1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("OTP यशस्वीपणे प्रमाणित")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("core.lbl.imageupload")
            .locale(MR_IN)
            .module(module)
            .tenant(tenant)
            .build();
        Message message2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("प्रतिमा यशस्वीरित्या अपलोड")
            .build();

        List<Message> modelMessages = Arrays.asList(message1, message2);

        messageService.updateMessagesForModule(tenant, modelMessages, user);

        verify(messageCacheRepository, times(1)).bustCacheEntry(MR_IN, tenant);
    }

    @Test
    public void test_should_delete_messages() {
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(MR_IN)
            .module("module1")
            .tenant(new Tenant("tenant1"))
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module2")
            .tenant(new Tenant("tenant1"))
            .build();
        final MessageIdentity messageIdentity3 = MessageIdentity.builder()
            .code("code3")
            .locale(ENGLISH_INDIA)
            .module("module3")
            .tenant(new Tenant("tenant2"))
            .build();

        List<MessageIdentity> messageIdentities = Arrays.asList(messageIdentity1, messageIdentity2, messageIdentity3);

        messageService.delete(messageIdentities);

        verify(messageRepository, times(1))
            .delete("tenant1", MR_IN, "module1", Collections.singletonList("code1"));
        verify(messageRepository, times(1))
            .delete("tenant1", ENGLISH_INDIA, "module2", Collections.singletonList("code2"));
        verify(messageRepository, times(1))
            .delete("tenant2", ENGLISH_INDIA, "module3", Collections.singletonList("code3"));
    }

    @Test
    public void test_should_delete_cache_for_deleted_messages() {
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("code1")
            .locale(MR_IN)
            .module("module1")
            .tenant(new Tenant("tenant1"))
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("code2")
            .locale(ENGLISH_INDIA)
            .module("module2")
            .tenant(new Tenant("tenant1"))
            .build();
        final MessageIdentity messageIdentity3 = MessageIdentity.builder()
            .code("code3")
            .locale(ENGLISH_INDIA)
            .module("module3")
            .tenant(new Tenant("tenant2"))
            .build();

        List<MessageIdentity> messageIdentities = Arrays.asList(messageIdentity1, messageIdentity2, messageIdentity3);

        messageService.delete(messageIdentities);

        verify(messageCacheRepository, times(1))
            .bustCacheEntry(MR_IN, new Tenant("tenant1"));
        verify(messageCacheRepository, times(1))
            .bustCacheEntry(ENGLISH_INDIA, new Tenant("tenant2"));
    }


    private List<Message> getMessages() {
        final MessageIdentity messageIdentity1 = MessageIdentity.builder()
            .code("core.msg.OTPvalidated")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant(TENANT_ID))
            .build();
        Message message1 = Message.builder()
            .messageIdentity(messageIdentity1)
            .message("OTP यशस्वीपणे प्रमाणित")
            .build();
        final MessageIdentity messageIdentity2 = MessageIdentity.builder()
            .code("core.lbl.imageupload")
            .locale(MR_IN)
            .module("module")
            .tenant(new Tenant(TENANT_ID))
            .build();
        Message message2 = Message.builder()
            .messageIdentity(messageIdentity2)
            .message("प्रतिमा यशस्वीरित्या अपलोड")
            .build();
        final MessageIdentity messageIdentity3 = MessageIdentity.builder()
            .code("core.msg.entermobileno")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(new Tenant(TENANT_ID))
            .build();
        Message message3 = Message.builder()
            .messageIdentity(messageIdentity3)
            .message("EnterMobileNumber")
            .build();
        final MessageIdentity messageIdentity4 = MessageIdentity.builder()
            .code("core.msg.enterfullname")
            .locale(ENGLISH_INDIA)
            .module("module")
            .tenant(new Tenant(TENANT_ID))
            .build();
        Message message4 = Message.builder()
            .messageIdentity(messageIdentity4)
            .message("Enter fullname")
            .build();

        return (Arrays.asList(message1, message2, message3, message4));
    }

}