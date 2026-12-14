package net.coderbot.iris.shaderpack;

import net.coderbot.iris.compat.function.BooleanConsumer;
import it.unimi.dsi.fastutil.objects.*;
import net.coderbot.iris.Iris;
import net.coderbot.iris.gl.IrisRenderSystem;
import net.coderbot.iris.gl.blending.*;
import net.coderbot.iris.gl.texture.TextureScaleOverride;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import net.coderbot.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.coderbot.iris.shaderpack.texture.TextureStage;

import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The parsed representation of the shaders.properties file. This class is not meant to be stored permanently, rather
 * it merely exists as an intermediate step until we build up PackDirectives and ProgramDirectives objects from the
 * values in here & the values parsed from shader source code.
 */
public class ShaderProperties {
    private final Map<String, List<String>> profiles = new LinkedHashMap<>();
    private final Map<String, List<String>> subScreenOptions = new HashMap<>();
    private final Map<String, Integer> subScreenColumnCount = new HashMap<>();
    // TODO: private Map<String, String> optifineVersionRequirements;
    // TODO: Parse custom uniforms / variables
    private final Object2ObjectMap<String, AlphaTestOverride> alphaTestOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2FloatMap<String> viewportScaleOverrides = new Object2FloatOpenHashMap<>();
    private final Object2ObjectMap<String, TextureScaleOverride> textureScaleOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, BlendModeOverride> blendModeOverrides = new Object2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, ArrayList<BufferBlendInformation>> bufferBlendOverrides = new Object2ObjectOpenHashMap<>();
    private final EnumMap<TextureStage, Object2ObjectMap<String, String>> customTextures = new EnumMap<>(TextureStage.class);
    private final Object2ObjectMap<String, Object2BooleanMap<String>> explicitFlips = new Object2ObjectOpenHashMap<>();
    private CloudSetting cloudSetting = CloudSetting.DEFAULT;
    private OptionalBoolean oldHandLight = OptionalBoolean.DEFAULT;
    private OptionalBoolean dynamicHandLight = OptionalBoolean.DEFAULT;
    private OptionalBoolean supportsColorCorrection = OptionalBoolean.DEFAULT;
    private OptionalBoolean oldLighting = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowTerrain = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowTranslucent = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowEntities = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowPlayer = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowBlockEntities = OptionalBoolean.DEFAULT;
    private OptionalBoolean underwaterOverlay = OptionalBoolean.DEFAULT;
    private OptionalBoolean sun = OptionalBoolean.DEFAULT;
    private OptionalBoolean moon = OptionalBoolean.DEFAULT;
    private OptionalBoolean stars = OptionalBoolean.DEFAULT;
    private OptionalBoolean vignette = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceSolid = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceCutout = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceCutoutMipped = OptionalBoolean.DEFAULT;
    private OptionalBoolean backFaceTranslucent = OptionalBoolean.DEFAULT;
    private OptionalBoolean rainDepth = OptionalBoolean.DEFAULT;
    private OptionalBoolean concurrentCompute = OptionalBoolean.DEFAULT;
    private OptionalBoolean beaconBeamDepth = OptionalBoolean.DEFAULT;
    private OptionalBoolean separateAo = OptionalBoolean.DEFAULT;
    private OptionalBoolean breaksAnisotropy = OptionalBoolean.DEFAULT;
    private OptionalBoolean voxelizeLightBlocks = OptionalBoolean.DEFAULT;
    private OptionalBoolean frustumCulling = OptionalBoolean.DEFAULT;
    private OptionalBoolean shadowCulling = OptionalBoolean.DEFAULT;
    private ShadowCullState shadowCullState = ShadowCullState.DEFAULT;
    private OptionalBoolean shadowEnabled = OptionalBoolean.DEFAULT;
    private OptionalBoolean particlesBeforeDeferred = OptionalBoolean.DEFAULT;
    private OptionalBoolean prepareBeforeShadow = OptionalBoolean.DEFAULT;
    private List<String> sliderOptions = new ArrayList<>();
    private List<String> mainScreenOptions = null;
    private Integer mainScreenColumnCount = null;
    private String noiseTexturePath = null;
    private final Object2ObjectMap<String, String> conditionallyEnabledPrograms = new Object2ObjectOpenHashMap<>();
    private List<String> requiredFeatureFlags = new ArrayList<>();
    private List<String> optionalFeatureFlags = new ArrayList<>();
    private final Object2ObjectMap<String, net.coderbot.iris.gl.image.ImageInformation> customImages = new Object2ObjectOpenHashMap<>();
    private final it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.coderbot.iris.gl.buffer.ShaderStorageInfo> bufferObjects = new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>();
    private final Object2ObjectMap<String, String> irisCustomTextures = new Object2ObjectOpenHashMap<>();

    private ShaderProperties() {
        // empty
    }

    // TODO: Is there a better solution than having ShaderPack pass a root path to ShaderProperties to be able to read textures?
    public ShaderProperties(String contents, ShaderPackOptions shaderPackOptions, Iterable<StringPair> environmentDefines) {
        String preprocessedContents = PropertiesPreprocessor.preprocessSource(contents, shaderPackOptions, environmentDefines);

        Properties preprocessed = new OrderBackedProperties();
        Properties original = new OrderBackedProperties();
        try {
            preprocessed.load(new StringReader(preprocessedContents));
            original.load(new StringReader(contents));
        } catch (IOException e) {
            Iris.logger.error("Error loading shaders.properties!", e);
        }

        preprocessed.forEach((keyObject, valueObject) -> {
            String key = (String) keyObject;
            String value = (String) valueObject;

            if ("texture.noise".equals(key)) {
                noiseTexturePath = value;
                return;
            }

            if ("clouds".equals(key)) {
                if ("off".equals(value)) {
                    cloudSetting = CloudSetting.OFF;
                } else if ("fast".equals(value)) {
                    cloudSetting = CloudSetting.FAST;
                } else if ("fancy".equals(value)) {
                    cloudSetting = CloudSetting.FANCY;
                } else {
                    Iris.logger.error("Unrecognized clouds setting: " + value);
                }
            }

            handleBooleanDirective(key, value, "oldHandLight", bool -> oldHandLight = bool);
            handleBooleanDirective(key, value, "dynamicHandLight", bool -> dynamicHandLight = bool);
            handleBooleanDirective(key, value, "oldLighting", bool -> oldLighting = bool);
            handleBooleanDirective(key, value, "shadowTerrain", bool -> shadowTerrain = bool);
            handleBooleanDirective(key, value, "shadowTranslucent", bool -> shadowTranslucent = bool);
            handleBooleanDirective(key, value, "shadowEntities", bool -> shadowEntities = bool);
            handleBooleanDirective(key, value, "shadowPlayer", bool -> shadowPlayer = bool);
            handleBooleanDirective(key, value, "shadowBlockEntities", bool -> shadowBlockEntities = bool);
            handleBooleanDirective(key, value, "underwaterOverlay", bool -> underwaterOverlay = bool);
            handleBooleanDirective(key, value, "sun", bool -> sun = bool);
            handleBooleanDirective(key, value, "moon", bool -> moon = bool);
            handleBooleanDirective(key, value, "stars", bool -> stars = bool);
            handleBooleanDirective(key, value, "vignette", bool -> vignette = bool);
            handleBooleanDirective(key, value, "backFace.solid", bool -> backFaceSolid = bool);
            handleBooleanDirective(key, value, "backFace.cutout", bool -> backFaceCutout = bool);
            handleBooleanDirective(key, value, "backFace.cutoutMipped", bool -> backFaceCutoutMipped = bool);
            handleBooleanDirective(key, value, "backFace.translucent", bool -> backFaceTranslucent = bool);
            handleBooleanDirective(key, value, "rain.depth", bool -> rainDepth = bool);
            handleBooleanDirective(key, value, "allowConcurrentCompute", bool -> concurrentCompute = bool);
            handleBooleanDirective(key, value, "beacon.beam.depth", bool -> beaconBeamDepth = bool);
            handleBooleanDirective(key, value, "separateAo", bool -> separateAo = bool);
            handleBooleanDirective(key, value, "breaksAnisotropy", bool -> breaksAnisotropy = bool);
            handleBooleanDirective(key, value, "voxelizeLightBlocks", bool -> voxelizeLightBlocks = bool);
            handleBooleanDirective(key, value, "frustum.culling", bool -> frustumCulling = bool);
            handleBooleanDirective(key, value, "shadow.enabled", bool -> shadowEnabled = bool);
            if ("shadow.culling".equals(key)) {
                if ("false".equals(value)) {
                    shadowCulling = OptionalBoolean.FALSE;
                    shadowCullState = ShadowCullState.DISTANCE;
                } else if ("true".equals(value)) {
                    shadowCulling = OptionalBoolean.TRUE;
                    shadowCullState = ShadowCullState.ADVANCED;
                } else if ("reversed".equals(value) || "safe_zone".equals(value)) {
                    shadowCulling = OptionalBoolean.FALSE;
                    shadowCullState = ShadowCullState.SAFE_ZONE;
                } else {
                    Iris.logger.warn("Unrecognized shadow.culling setting: " + value);
                }
            }
            handleBooleanDirective(key, value, "particles.before.deferred", bool -> particlesBeforeDeferred = bool);
            handleBooleanDirective(key, value, "prepareBeforeShadow", bool -> prepareBeforeShadow = bool);
            handleBooleanDirective(key, value, "supportsColorCorrection", bool -> supportsColorCorrection = bool);

            // TODO: Min optifine versions, shader options layout / appearance / profiles
            // TODO: Custom uniforms

            handlePassDirective("scale.", key, value, pass -> {
                float scale;

                try {
                    scale = Float.parseFloat(value);
                } catch (NumberFormatException e) {
                    Iris.logger.error("Unable to parse scale directive for " + pass + ": " + value, e);
                    return;
                }

                viewportScaleOverrides.put(pass, scale);
            });

            handlePassDirective("size.buffer.", key, value, pass -> {
                String[] parts = value.trim().split("\\s+");

                if (parts.length != 2) {
                    Iris.logger.error("Unable to parse size.buffer directive for " + pass + ": " + value);
                    return;
                }

                textureScaleOverrides.put(pass, new TextureScaleOverride(parts[0], parts[1]));
            });

            handlePassDirective("alphaTest.", key, value, pass -> {
                if ("off".equals(value)) {
                    alphaTestOverrides.put(pass, AlphaTestOverride.OFF);
                    return;
                }

                String[] parts = value.split(" ");

                if (parts.length > 2) {
                    Iris.logger.warn("Weird alpha test directive for " + pass + " contains more parts than we expected: " + value);
                } else if (parts.length < 2) {
                    Iris.logger.error("Invalid alpha test directive for " + pass + ": " + value);
                    return;
                }

                Optional<AlphaTestFunction> function = AlphaTestFunction.fromString(parts[0]);

                if (!function.isPresent()) {
                    Iris.logger.error("Unable to parse alpha test directive for " + pass + ", unknown alpha test function " + parts[0] + ": " + value);
                    return;
                }

                float reference;

                try {
                    reference = Float.parseFloat(parts[1]);
                } catch (NumberFormatException e) {
                    Iris.logger.error("Unable to parse alpha test directive for " + pass + ": " + value, e);
                    return;
                }

                alphaTestOverrides.put(pass, new AlphaTestOverride(new AlphaTest(function.get(), reference)));
            });

            handlePassDirective("blend.", key, value, pass -> {
                if (pass.contains(".")) {

                    if (!IrisRenderSystem.supportsBufferBlending()) {
                        throw new RuntimeException("Buffer blending is not supported on this platform, however it was attempted to be used!");
                    }

                    String[] parts = pass.split("\\.");
                    int index = PackRenderTargetDirectives.LEGACY_RENDER_TARGETS.indexOf(parts[1]);

                    if (index == -1 && parts[1].startsWith("colortex")) {
                        String id = parts[1].substring("colortex".length());

                        try {
                            index = Integer.parseInt(id);
                        } catch (NumberFormatException e) {
                            throw new RuntimeException("Failed to parse buffer blend!", e);
                        }
                    }

                    if (index == -1) {
                        throw new RuntimeException("Failed to parse buffer blend! index = " + index);
                    }

                    if ("off".equals(value)) {
                        bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>()).add(new BufferBlendInformation(index, null));
                        return;
                    }

                    String[] modeArray = value.split(" ");
                    int[] modes = new int[modeArray.length];

                    int i = 0;
                    for (String modeName : modeArray) {
                        modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
                        i++;
                    }

                    bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>()).add(new BufferBlendInformation(index, new BlendMode(modes[0], modes[1], modes[2], modes[3])));

                    return;
                }

                if ("off".equals(value)) {
                    blendModeOverrides.put(pass, BlendModeOverride.OFF);
                    return;
                }

                String[] modeArray = value.split(" ");
                int[] modes = new int[modeArray.length];

                int i = 0;
                for (String modeName : modeArray) {
                    modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
                    i++;
                }

                blendModeOverrides.put(pass, new BlendModeOverride(new BlendMode(modes[0], modes[1], modes[2], modes[3])));
            });

            handleProgramEnabledDirective("program.", key, value, program -> {
                conditionallyEnabledPrograms.put(program, value);
            });

            handleTwoArgDirective("texture.", key, value, (stageName, samplerName) -> {
                String[] parts = value.split(" ");

                // TODO: Support raw textures
                if (parts.length > 1) {
                    Iris.logger.warn("Custom texture directive for stage " + stageName + ", sampler " + samplerName + " contains more parts than we expected: " + value);
                    return;
                }

                Optional<TextureStage> optionalTextureStage = TextureStage.parse(stageName);

                if (!optionalTextureStage.isPresent()) {
                    Iris.logger.warn("Unknown texture stage " + "\"" + stageName + "\"," + " ignoring custom texture directive for " + key);
                    return;
                }

                TextureStage stage = optionalTextureStage.get();

                customTextures.computeIfAbsent(stage, _stage -> new Object2ObjectOpenHashMap<>())
                        .put(samplerName, value);
            });

            handlePassDirective("customTexture.", key, value, samplerName -> {
                String[] parts = value.split(" ");
                if (parts.length > 1) {
                    Iris.logger.warn("Global customTexture directive for sampler " + samplerName + " contains more parts than expected: " + value);
                    return;
                }
                irisCustomTextures.put(samplerName, value);
                for (TextureStage stage : TextureStage.values()) {
                    customTextures.computeIfAbsent(stage, _stage -> new Object2ObjectOpenHashMap<>())
                            .put(samplerName, value);
                }
            });

            handlePassDirective("image.", key, value, imageName -> {
                parseCustomImage(imageName, value, shaderPackOptions);
            });

            handlePassDirective("bufferObject.", key, value, indexStr -> {
                parseBufferObject(indexStr, value);
            });

            handleTwoArgDirective("flip.", key, value, (pass, buffer) -> {
                handleBooleanValue(key, value, shouldFlip -> {
                    explicitFlips.computeIfAbsent(pass, _pass -> new Object2BooleanOpenHashMap<>())
                            .put(buffer, shouldFlip);
                });
            });


            handleWhitespacedListDirective(key, value, "iris.features.required", options -> requiredFeatureFlags = options);
            handleWhitespacedListDirective(key, value, "iris.features.optional", options -> optionalFeatureFlags = options);

            // TODO: Buffer size directives
            // TODO: Conditional program enabling directives
        });

        // We need to use a non-preprocessed property file here since we don't want any weird preprocessor changes to be applied to the screen/value layout.
        original.forEach((keyObject, valueObject) -> {
            String key = (String) keyObject;
            String value = (String) valueObject;

            // Defining "sliders" multiple times in the properties file will only result in
            // the last definition being used, should be tested if behavior matches OptiFine
            handleWhitespacedListDirective(key, value, "sliders", sliders -> sliderOptions = sliders);
            handlePrefixedWhitespacedListDirective("profile.", key, value, profiles::put);

            if (handleIntDirective(key, value, "screen.columns", columns -> mainScreenColumnCount = columns)) {
                return;
            }

            if (handleAffixedIntDirective("screen.", ".columns", key, value, subScreenColumnCount::put)) {
                return;
            }

            handleWhitespacedListDirective(key, value, "screen", options -> mainScreenOptions = options);
            handlePrefixedWhitespacedListDirective("screen.", key, value, subScreenOptions::put);
        });
    }

    private static void handleBooleanValue(String key, String value, BooleanConsumer handler) {
        if ("true".equals(value) || "1".equals(value)) {
            handler.accept(true);
        } else if ("false".equals(value) || "0".equals(value)) {
            handler.accept(false);
        } else {
            Iris.logger.warn("Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or false");
        }
    }

    private static void handleBooleanDirective(String key, String value, String expectedKey, Consumer<OptionalBoolean> handler) {
        if (!expectedKey.equals(key)) {
            return;
        }

        if ("true".equals(value) || "1".equals(value)) {
            handler.accept(OptionalBoolean.TRUE);
        } else if ("false".equals(value) || "0".equals(value)) {
            handler.accept(OptionalBoolean.FALSE);
        } else {
            Iris.logger.warn("Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or false");
        }
    }

    private static boolean handleIntDirective(String key, String value, String expectedKey, Consumer<Integer> handler) {
        if (!expectedKey.equals(key)) {
            return false;
        }

        try {
            int result = Integer.parseInt(value);

            handler.accept(result);
        } catch (NumberFormatException nex) {
            Iris.logger.warn("Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
        }

        return true;
    }

    private static boolean handleAffixedIntDirective(String prefix, String suffix, String key, String value, BiConsumer<String, Integer> handler) {
        if (key.startsWith(prefix) && key.endsWith(suffix)) {
            int substrBegin = prefix.length();
            int substrEnd = key.length() - suffix.length();

            if (substrEnd <= substrBegin) {
                return false;
            }

            String affixStrippedKey = key.substring(substrBegin, substrEnd);

            try {
                int result = Integer.parseInt(value);

                handler.accept(affixStrippedKey, result);
            } catch (NumberFormatException nex) {
                Iris.logger.warn("Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
            }

            return true;
        }

        return false;
    }

    private static void handlePassDirective(String prefix, String key, String value, Consumer<String> handler) {
        if (key.startsWith(prefix)) {
            String pass = key.substring(prefix.length());

            handler.accept(pass);
        }
    }

    private static void handleProgramEnabledDirective(String prefix, String key, String value, Consumer<String> handler) {
        if (key.startsWith(prefix)) {
            int dotIdx = key.indexOf(".", prefix.length());
            if (dotIdx > prefix.length()) {
                String program = key.substring(prefix.length(), dotIdx);
                handler.accept(program);
            }
        }
    }

    private static void handleWhitespacedListDirective(String key, String value, String expectedKey, Consumer<List<String>> handler) {
        if (!expectedKey.equals(key)) {
            return;
        }

        String[] elements = value.split(" +");

        handler.accept(Arrays.asList(elements));
    }

    private static void handlePrefixedWhitespacedListDirective(String prefix, String key, String value, BiConsumer<String, List<String>> handler) {
        if (key.startsWith(prefix)) {
            String prefixStrippedKey = key.substring(prefix.length());
            String[] elements = value.split(" +");

            handler.accept(prefixStrippedKey, Arrays.asList(elements));
        }
    }

    private static void handleTwoArgDirective(String prefix, String key, String value, BiConsumer<String, String> handler) {
        if (key.startsWith(prefix)) {
            int endOfPassIndex = key.indexOf(".", prefix.length());
            String stage = key.substring(prefix.length(), endOfPassIndex);
            String sampler = key.substring(endOfPassIndex + 1);

            handler.accept(stage, sampler);
        }
    }

    public static ShaderProperties empty() {
        return new ShaderProperties();
    }

    public CloudSetting getCloudSetting() {
        return cloudSetting;
    }

    public OptionalBoolean getOldHandLight() {
        return oldHandLight;
    }

    public OptionalBoolean getDynamicHandLight() {
        return dynamicHandLight;
    }

    public OptionalBoolean getOldLighting() {
        return oldLighting;
    }

    public OptionalBoolean getShadowTerrain() {
        return shadowTerrain;
    }

    public OptionalBoolean getShadowTranslucent() {
        return shadowTranslucent;
    }

    public OptionalBoolean getShadowEntities() {
        return shadowEntities;
    }

    public OptionalBoolean getShadowPlayer() {
        return shadowPlayer;
    }

    public OptionalBoolean getShadowBlockEntities() {
        return shadowBlockEntities;
    }

    public OptionalBoolean getUnderwaterOverlay() {
        return underwaterOverlay;
    }

    public OptionalBoolean getSun() {
        return sun;
    }

    public OptionalBoolean getMoon() {
        return moon;
    }

    public OptionalBoolean getStars() {
        return stars;
    }

    public OptionalBoolean getVignette() {
        return vignette;
    }

    public OptionalBoolean getBackFaceSolid() {
        return backFaceSolid;
    }

    public OptionalBoolean getBackFaceCutout() {
        return backFaceCutout;
    }

    public OptionalBoolean getBackFaceCutoutMipped() {
        return backFaceCutoutMipped;
    }

    public OptionalBoolean getBackFaceTranslucent() {
        return backFaceTranslucent;
    }

    public OptionalBoolean getRainDepth() {
        return rainDepth;
    }

    public OptionalBoolean getBeaconBeamDepth() {
        return beaconBeamDepth;
    }

    public OptionalBoolean getSeparateAo() {
        return separateAo;
    }

    public OptionalBoolean getFrustumCulling() {
        return frustumCulling;
    }

    public OptionalBoolean getShadowCulling() {
        return shadowCulling;
    }

    public OptionalBoolean getShadowEnabled() {
        return shadowEnabled;
    }

    public OptionalBoolean getParticlesBeforeDeferred() {
        return particlesBeforeDeferred;
    }

    public OptionalBoolean getConcurrentCompute() {
        return concurrentCompute;
    }

    public OptionalBoolean getPrepareBeforeShadow() {
        return prepareBeforeShadow;
    }

    public Object2ObjectMap<String, AlphaTestOverride> getAlphaTestOverrides() {
        return alphaTestOverrides;
    }

    public Object2FloatMap<String> getViewportScaleOverrides() {
        return viewportScaleOverrides;
    }

    public Object2ObjectMap<String, TextureScaleOverride> getTextureScaleOverrides() {
        return textureScaleOverrides;
    }

    public Object2ObjectMap<String, BlendModeOverride> getBlendModeOverrides() {
        return blendModeOverrides;
    }

    public Object2ObjectMap<String, ArrayList<BufferBlendInformation>> getBufferBlendOverrides() {
        return bufferBlendOverrides;
    }

    public EnumMap<TextureStage, Object2ObjectMap<String, String>> getCustomTextures() {
        return customTextures;
    }

    public Optional<String> getNoiseTexturePath() {
        return Optional.ofNullable(noiseTexturePath);
    }

    public Object2ObjectMap<String, String> getConditionallyEnabledPrograms() {
        return conditionallyEnabledPrograms;
    }

    public List<String> getSliderOptions() {
        return sliderOptions;
    }

    public Map<String, List<String>> getProfiles() {
        return profiles;
    }

    public Optional<List<String>> getMainScreenOptions() {
        return Optional.ofNullable(mainScreenOptions);
    }

    public Map<String, List<String>> getSubScreenOptions() {
        return subScreenOptions;
    }

    public Optional<Integer> getMainScreenColumnCount() {
        return Optional.ofNullable(mainScreenColumnCount);
    }

    public Map<String, Integer> getSubScreenColumnCount() {
        return subScreenColumnCount;
    }

    public Object2ObjectMap<String, Object2BooleanMap<String>> getExplicitFlips() {
        return explicitFlips;
    }

    public List<String> getRequiredFeatureFlags() {
        return requiredFeatureFlags;
    }

    public List<String> getOptionalFeatureFlags() {
        return optionalFeatureFlags;
    }

    public OptionalBoolean supportsColorCorrection() {
        return supportsColorCorrection;
    }

    public ShadowCullState getShadowCullState() {
        return shadowCullState;
    }

    public Object2ObjectMap<String, net.coderbot.iris.gl.image.ImageInformation> getCustomImages() {
        return customImages;
    }

    public it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.coderbot.iris.gl.buffer.ShaderStorageInfo> getBufferObjects() {
        return bufferObjects;
    }

    public Object2ObjectMap<String, String> getIrisCustomTextures() {
        return irisCustomTextures;
    }

    private static int parseIntOrOption(String token, ShaderPackOptions shaderPackOptions) {
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException e) {
            if (shaderPackOptions != null && shaderPackOptions.getOptionValues() != null) {
                Optional<String> optVal = shaderPackOptions.getOptionValues().getStringValue(token);
                if (optVal.isPresent()) {
                    return Integer.parseInt(optVal.get());
                }
            }
            throw e;
        }
    }

    private void parseCustomImage(String imageName, String value, ShaderPackOptions shaderPackOptions) {
        if (customImages.size() >= 16) {
            Iris.logger.error("Maximum of 16 custom images exceeded, cannot add: " + imageName);
            return;
        }
        String[] parts = value.trim().split("\\s+");
        if (parts.length < 7) {
            Iris.logger.error("Invalid custom image directive for " + imageName + ": " + value);
            return;
        }
        try {
            String samplerName = parts[0];
            if ("none".equalsIgnoreCase(samplerName) || "null".equalsIgnoreCase(samplerName) || samplerName.isEmpty()) {
                samplerName = null;
            }
            Optional<net.coderbot.iris.gl.texture.PixelFormat> pixelFormatOpt =
                    net.coderbot.iris.gl.texture.PixelFormat.fromString(parts[1].toUpperCase(Locale.ROOT));
            if (!pixelFormatOpt.isPresent()) {
                Iris.logger.error("Invalid pixel format for custom image {}: {}", imageName, parts[1]);
                return;
            }
            Optional<net.coderbot.iris.gl.texture.InternalTextureFormat> internalFormatOpt =
                    net.coderbot.iris.gl.texture.InternalTextureFormat.fromString(parts[2].toUpperCase(Locale.ROOT));
            if (!internalFormatOpt.isPresent()) {
                Iris.logger.error("Invalid internal format for custom image {}: {}", imageName, parts[2]);
                return;
            }
            Optional<net.coderbot.iris.gl.texture.PixelType> pixelTypeOpt =
                    net.coderbot.iris.gl.texture.PixelType.fromString(parts[3].toUpperCase(Locale.ROOT));
            if (!pixelTypeOpt.isPresent()) {
                Iris.logger.error("Invalid pixel type for custom image {}: {}", imageName, parts[3]);
                return;
            }
            boolean clear = Boolean.parseBoolean(parts[4]);
            boolean relative = Boolean.parseBoolean(parts[5]);

            net.coderbot.iris.gl.image.ImageInformation imageInfo;
            if (parts.length == 7) {
                int width = parseIntOrOption(parts[6], shaderPackOptions);
                imageInfo = new net.coderbot.iris.gl.image.ImageInformation(
                        imageName, samplerName, net.coderbot.iris.gl.texture.TextureType.TEXTURE_1D,
                        pixelFormatOpt.get(), internalFormatOpt.get(), pixelTypeOpt.get(),
                        width, 1, 1, clear, false, 1.0f, 1.0f);
            } else if (parts.length == 8) {
                if (relative) {
                    float relW = Float.parseFloat(parts[6]);
                    float relH = Float.parseFloat(parts[7]);
                    imageInfo = new net.coderbot.iris.gl.image.ImageInformation(
                            imageName, samplerName, net.coderbot.iris.gl.texture.TextureType.TEXTURE_2D,
                            pixelFormatOpt.get(), internalFormatOpt.get(), pixelTypeOpt.get(),
                            0, 0, 1, clear, true, relW, relH);
                } else {
                    int width = parseIntOrOption(parts[6], shaderPackOptions);
                    int height = parseIntOrOption(parts[7], shaderPackOptions);
                    imageInfo = new net.coderbot.iris.gl.image.ImageInformation(
                            imageName, samplerName, net.coderbot.iris.gl.texture.TextureType.TEXTURE_2D,
                            pixelFormatOpt.get(), internalFormatOpt.get(), pixelTypeOpt.get(),
                            width, height, 1, clear, false, 1.0f, 1.0f);
                }
            } else {
                int width = parseIntOrOption(parts[6], shaderPackOptions);
                int height = parseIntOrOption(parts[7], shaderPackOptions);
                int depth = parseIntOrOption(parts[8], shaderPackOptions);
                imageInfo = new net.coderbot.iris.gl.image.ImageInformation(
                        imageName, samplerName, net.coderbot.iris.gl.texture.TextureType.TEXTURE_3D,
                        pixelFormatOpt.get(), internalFormatOpt.get(), pixelTypeOpt.get(),
                        width, height, depth, clear, false, 1.0f, 1.0f);
            }

            customImages.put(imageName, imageInfo);
            Iris.logger.info("[CustomImages] Parsed custom image {} -> {}", imageName, imageInfo);
        } catch (NumberFormatException e) {
            Iris.logger.error("Failed to parse dimensions for custom image {}: {}", imageName, value, e);
        }
    }

    private void parseBufferObject(String indexStr, String value) {
        try {
            int index = Integer.parseInt(indexStr.trim());
            if (index < 0 || index > 8) {
                Iris.logger.error("SSBO index {} out of allowed range 0..8", index);
                return;
            }
            String[] parts = value.trim().split("\\s+");
            if (parts.length < 1) {
                return;
            }
            long size = Long.parseLong(parts[0]);
            if (size < 1) {
                return;
            }
            net.coderbot.iris.gl.buffer.ShaderStorageInfo info;
            if (parts.length >= 4 && "true".equalsIgnoreCase(parts[1])) {
                float scaleX = Float.parseFloat(parts[2]);
                float scaleY = Float.parseFloat(parts[3]);
                info = new net.coderbot.iris.gl.buffer.ShaderStorageInfo(size, true, scaleX, scaleY);
            } else {
                info = new net.coderbot.iris.gl.buffer.ShaderStorageInfo(size, false, 1.0f, 1.0f);
            }
            bufferObjects.put(index, info);
            Iris.logger.info("[SSBO] Parsed bufferObject.{} -> {}", index, info);
        } catch (NumberFormatException e) {
            Iris.logger.error("Failed to parse bufferObject.{}: {}", indexStr, value, e);
        }
    }
}
