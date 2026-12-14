package net.coderbot.iris.shaderpack.preprocessor;

import net.coderbot.iris.Iris;
import net.coderbot.iris.shaderpack.StringPair;
import net.coderbot.iris.shaderpack.option.ShaderPackOptions;
import org.anarres.cpp.*;

import java.io.IOException;
import java.util.*;

public class PropertiesPreprocessor {
    private static final String[] DIRECTIVE_PREFIXES = Arrays.stream(PreprocessorCommand.values())
            .map(command -> "#" + command.name().replace("PP_", "").toLowerCase(Locale.ROOT))
            .toArray(String[]::new);

    // Derived from ShaderProcessor.glslPreprocessSource, updated to Iris 1.7+ macro substitution rules
    public static String preprocessSource(String source, ShaderPackOptions shaderPackOptions, Iterable<StringPair> environmentDefines) {
        if (source.contains(PropertyCollectingListener.PROPERTY_MARKER) || source.contains("IRIS_PASSTHROUGHBACKSLASH")) {
            throw new RuntimeException("Some shader author is trying to exploit internal Iris implementation details, stop!");
        }

        List<String> booleanValues = getBooleanValues(shaderPackOptions);
        Map<String, String> stringValues = getStringValues(shaderPackOptions);

        try (Preprocessor pp = new Preprocessor()) {
            for (String value : booleanValues) {
                pp.addMacro(value);
            }

            for (StringPair envDefine : environmentDefines) {
                pp.addMacro(envDefine.getKey(), envDefine.getValue());
            }

            stringValues.forEach((name, value) -> {
                try {
                    pp.addMacro(name, value);
                } catch (LexerException e) {
                    e.printStackTrace();
                }
            });

            return process(pp, source);
        } catch (IOException e) {
            throw new RuntimeException("Unexpected IOException while processing macros", e);
        } catch (LexerException e) {
            throw new RuntimeException("Unexpected LexerException processing macros", e);
        }
    }

    public static String preprocessSource(String source, Iterable<StringPair> environmentDefines) {
        if (source.contains(PropertyCollectingListener.PROPERTY_MARKER) || source.contains("IRIS_PASSTHROUGHBACKSLASH")) {
            throw new RuntimeException("Some shader author is trying to exploit internal Iris implementation details, stop!");
        }

        try (Preprocessor preprocessor = new Preprocessor()) {
            for (StringPair envDefine : environmentDefines) {
                preprocessor.addMacro(envDefine.getKey(), envDefine.getValue());
            }

            return process(preprocessor, source);
        } catch (IOException e) {
            throw new RuntimeException("Unexpected IOException while processing macros", e);
        } catch (LexerException e) {
            throw new RuntimeException("Unexpected LexerException processing macros", e);
        }
    }

    private static String process(Preprocessor preprocessor, String source) {
        preprocessor.setListener(new PropertiesCommentListener());
        PropertyCollectingListener listener = new PropertyCollectingListener();
        preprocessor.setListener(listener);

        source = cleanLines(source);
        source = source.replace("\\", "IRIS_PASSTHROUGHBACKSLASH");

        preprocessor.addInput(new StringLexerSource(source, true));
        preprocessor.addFeature(Feature.KEEPCOMMENTS);

        final StringBuilder builder = new StringBuilder();

        try {
            for (; ; ) {
                final Token tok = preprocessor.token();
                if (tok == null) break;
                if (tok.getType() == Token.EOF) break;
                builder.append(tok.getText());
            }
        } catch (final Exception e) {
            Iris.logger.error("Properties pre-processing failed", e);
        }

        source = builder.toString();

        return (listener.collectLines() + source).replace("IRIS_PASSTHROUGHBACKSLASH", "\\");
    }

    private static String cleanLines(String source) {
        final StringBuilder out = new StringBuilder(source.length());
        boolean first = true;
        int start = 0;
        final int length = source.length();
        while (start <= length) {
            int end = start;
            while (end < length && source.charAt(end) != '\n' && source.charAt(end) != '\r') {
                end++;
            }
            final String line = source.substring(start, end).trim();
            if (!line.isEmpty()) {
                if (!first) {
                    out.append('\n');
                }
                first = false;
                out.append(cleanLine(line));
            }
            if (end < length && source.charAt(end) == '\r' && end + 1 < length && source.charAt(end + 1) == '\n') {
                end++;
            }
            start = end + 1;
        }
        return out.append('\n').toString();
    }

    private static String cleanLine(String line) {
        if (line.startsWith("#")) {
            for (String prefix : DIRECTIVE_PREFIXES) {
                if (line.startsWith(prefix)) {
                    return line;
                }
            }
            return "";
        }
        return line.indexOf('#') < 0 ? line : line.replace("#", "");
    }

    private static List<String> getBooleanValues(ShaderPackOptions shaderPackOptions) {
        List<String> booleanValues = new ArrayList<>();

        shaderPackOptions.getOptionSet().getBooleanOptions().forEach((string, value) -> {
            boolean trueValue = shaderPackOptions.getOptionValues().getBooleanValueOrDefault(string);

            if (trueValue) {
                booleanValues.add(string);
            }
        });

        return booleanValues;
    }

    private static Map<String, String> getStringValues(ShaderPackOptions shaderPackOptions) {
        Map<String, String> stringValues = new HashMap<>();

        shaderPackOptions.getOptionSet().getStringOptions().forEach(
                (optionName, value) -> stringValues.put(optionName, shaderPackOptions.getOptionValues().getStringValueOrDefault(optionName)));

        return stringValues;
    }
}
