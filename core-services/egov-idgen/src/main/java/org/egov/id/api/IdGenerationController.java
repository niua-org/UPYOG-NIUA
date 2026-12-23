package org.egov.id.api;

import jakarta.validation.Valid;
import org.egov.id.model.IdGenerationRequest;
import org.egov.id.model.IdGenerationResponse;
import org.egov.id.service.IdGenerationService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * api's related to the IdGeneration Controller
 *
 * @author Pavan Kumar Kamma
 */
@RestController
@RequestMapping(path = "/id/")
public class IdGenerationController {

	private final IdGenerationService idGenerationService;

	public IdGenerationController(IdGenerationService idGenerationService) {
		this.idGenerationService = idGenerationService;
	}

	/**
	 * description: generate unique ID for property
	 *
	 * @param idGenerationRequest request body
	 * @return IdGenerationResponse generated ids
	 */
	@PostMapping(path = "_generate")
	public IdGenerationResponse generateIdResponse(
			@RequestBody @Valid IdGenerationRequest idGenerationRequest) throws Exception {

		IdGenerationResponse idGenerationResponse = idGenerationService.generateIdResponse(idGenerationRequest);

		return idGenerationResponse;
	}

}