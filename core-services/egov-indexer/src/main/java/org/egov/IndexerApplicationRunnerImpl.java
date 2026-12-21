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

/**
 * Loads indexer YAML service maps at startup and exposes in-memory topic, version, and mapping indexes
 * consumed by Kafka listeners and {@link org.egov.infra.indexer.service.IndexerService}.
 */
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

	/**
	 * @param resourceLoader reads indexer YAML resources from configured paths
	 * @param applicationContext used to shut down the application when config loading fails
	 */
	public IndexerApplicationRunnerImpl(ResourceLoader resourceLoader, ApplicationContext applicationContext) {
		this.resourceLoader = resourceLoader;
		this.applicationContext = applicationContext;
	}

	/**
	 * {@inheritDoc}
	 * <p>Loads all configured indexer YAML mappings into {@link #mappingMaps}, {@link #versionMap},
	 * and {@link #topicMap}.</p>
	 */
	@Override
	public void run(final ApplicationArguments applicationArguments) {
		try {
			log.info("Reading yaml files......");
			readFiles();
		} catch (Exception e) {
			log.error("Exception while loading yaml files: ", e);
		}
	}

	/**
	 * Expands configured paths to concrete YAML file URLs, scanning folders when entries are directories.
	 *
	 * @param listOfFiles paths from {@code egov.indexer.yml.repo.path}
	 * @param fileTypesToResolve comma-separated extensions (for example {@code yaml,yml})
	 * @return resource URLs for indexer configuration files
	 */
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

	/**
	 * Lists configuration files with the given extensions directly under a folder.
	 *
	 * @param baseFolderPath filesystem path to scan
	 * @param fileTypes allowed file extensions
	 * @return file URIs for matching configs
	 * @throws RuntimeException if the folder does not exist
	 */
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

	/**
	 * Parses indexer YAML files and rebuilds mapping, version, and topic lookup maps.
	 * Triggers {@link #exitOnConfigFailure()} when any file fails to load.
	 */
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

	/**
	 * Exits the Spring application and JVM when mandatory indexer configuration could not be loaded.
	 */
	void exitOnConfigFailure() {
		log.error("Some of the config's file failed to Load. The service cannot be started");
		SpringApplication.exit(applicationContext);
		terminateJvm(1);
	}

	/**
	 * Terminates the JVM with the given status, unless {@code egov.indexer.skipProcessExit} is set for tests.
	 *
	 * @param status exit code passed to {@link System#exit(int)} (or the test hook)
	 */
	void terminateJvm(int status) {
		if (Boolean.parseBoolean(System.getProperty("egov.indexer.skipProcessExit", "false"))) {
			throw new IllegalStateException("exit:" + status);
		}
		systemExit.accept(status);
	}

	/** Topic to indexer {@link Mapping} loaded from YAML. */
	public ConcurrentHashMap<String, Mapping> getMappingMaps() {
		return mappingMaps;
	}

	/** Service-map version to list of topic mappings. */
	public ConcurrentHashMap<String, List<Mapping>> getVersionMap() {
		return versionMap;
	}

	/** Config key (for example COREINDEX) to Kafka topics. */
	public ConcurrentHashMap<String, List<String>> getTopicMaps() {
		return topicMap;
	}
}