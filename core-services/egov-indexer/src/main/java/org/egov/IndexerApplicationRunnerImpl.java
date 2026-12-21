package org.egov;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

import org.apache.tomcat.util.http.fileupload.IOUtils;
import org.egov.infra.indexer.web.contract.Mapping;
import org.egov.infra.indexer.web.contract.Services;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@Order(1)
public class IndexerApplicationRunnerImpl implements ApplicationRunner {

	private final ResourceLoader resourceLoader;
	private final ApplicationContext applicationContext;

	@Value("${egov.indexer.yml.repo.path}")
	private String yamllist;

	private final ConcurrentHashMap<String, Mapping> mappingMaps = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, List<Mapping>> versionMap = new ConcurrentHashMap<>();
	private final ConcurrentHashMap<String, List<String>> topicMap = new ConcurrentHashMap<>();

	private IntConsumer systemExit = System::exit;

	public IndexerApplicationRunnerImpl(ResourceLoader resourceLoader, ApplicationContext applicationContext) {
		this.resourceLoader = resourceLoader;
		this.applicationContext = applicationContext;
	}

	@Override
	public void run(final ApplicationArguments applicationArguments) {
		try {
			log.info("Reading yaml files......");
			readFiles();
		} catch (Exception e) {
			log.error("Exception while loading yaml files: ", e);
		}
	}

	public List<String> resolveAllConfigFolders(List<String> listOfFiles, String fileTypesToResolve) {
		List<String> fileList = new ArrayList<>();
		List<String> fileTypes = Arrays.asList(fileTypesToResolve.split("[,]"));

		for (String listOfFile : listOfFiles) {
			String[] fileName = listOfFile.split("[.]");
			if (fileTypes.contains(fileName[fileName.length - 1])) {
				fileList.add(listOfFile);
			} else {
				fileList.addAll(getFilesInFolder(listOfFile, fileTypes));
			}
		}
		return fileList;
	}

	public List<String> getFilesInFolder(String baseFolderPath, List<String> fileTypes) {
		File folder = new File(baseFolderPath);

		if (!folder.exists()) {
			throw new RuntimeException("Folder doesn't exists - " + baseFolderPath);
		}

		File[] listOfFiles = folder.listFiles();
		List<String> configFolderList = new ArrayList<>();

		if (listOfFiles == null) {
			return configFolderList;
		}

		for (File file : listOfFiles) {
			log.info("File {}", file.getName());
			String name = file.getName();
			String[] fileName = name.split("[.]");
			if (fileTypes.contains(fileName[fileName.length - 1])) {
				configFolderList.add(file.toURI().toString());
			}
		}
		return configFolderList;
	}

	public void readFiles() {
		mappingMaps.clear();
		versionMap.clear();
		topicMap.clear();
		ObjectMapper mapper = new ObjectMapper(new YAMLFactory());
		boolean failed = false;

		try {
			List<String> fileUrls = new ArrayList<>(Arrays.asList(yamllist.split(",")));
			if (fileUrls.isEmpty()) {
				fileUrls.add(yamllist);
			}
			String fileTypes = "yaml,yml";
			List<String> ymlUrlS = resolveAllConfigFolders(fileUrls, fileTypes);
			log.info(" These are all the files {}", ymlUrlS);

			if (ymlUrlS.isEmpty()) {
				throw new RuntimeException("There are no config files loaded. Service cannot start");
			}

			for (String yamlLocation : ymlUrlS) {
				log.info("Reading....: {}", yamlLocation);
				Resource resource = resourceLoader.getResource(yamlLocation);
				InputStream inputStream = null;
				try {
					inputStream = resource.getInputStream();
					Services service = mapper.readValue(inputStream, Services.class);
					String version = service.getServiceMaps().getVersion();
					for (Mapping mapping : service.getServiceMaps().getMappings()) {
						mappingMaps.put(mapping.getTopic(), mapping);
						if (!CollectionUtils.isEmpty(versionMap.get(version))) {
							versionMap.get(version).add(mapping);
						} else {
							List<Mapping> mappings = new ArrayList<>();
							mappings.add(mapping);
							versionMap.put(version, mappings);
						}
						if (!CollectionUtils.isEmpty(topicMap.get(mapping.getConfigKey().toString()))) {
							List<String> topics = topicMap.get(mapping.getConfigKey().toString());
							topics.add(mapping.getTopic());
							topicMap.put(mapping.getConfigKey().toString(), topics);
						} else {
							List<String> topics = new ArrayList<>();
							topics.add(mapping.getTopic());
							topicMap.put(mapping.getConfigKey().toString(), topics);
						}
					}
				} catch (Exception e) {
					log.error("Exception while fetching service map for: {}", yamlLocation, e);
					failed = true;
				} finally {
					IOUtils.closeQuietly(inputStream);
				}
			}
		} catch (Exception e) {
			log.error("Exception while loading yaml files: ", e);
			failed = true;
		}

		if (failed) {
			exitOnConfigFailure();
		}
	}

	void exitOnConfigFailure() {
		log.error("Some of the config's file failed to Load. The service cannot be started");
		SpringApplication.exit(applicationContext);
		terminateJvm(1);
	}

	void terminateJvm(int status) {
		if (Boolean.parseBoolean(System.getProperty("egov.indexer.skipProcessExit", "false"))) {
			throw new IllegalStateException("exit:" + status);
		}
		systemExit.accept(status);
	}

	public ConcurrentHashMap<String, Mapping> getMappingMaps() {
		return mappingMaps;
	}

	public ConcurrentHashMap<String, List<Mapping>> getVersionMap() {
		return versionMap;
	}

	public ConcurrentHashMap<String, List<String>> getTopicMaps() {
		return topicMap;
	}
}