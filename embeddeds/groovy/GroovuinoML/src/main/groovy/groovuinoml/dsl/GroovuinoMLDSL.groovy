package main.groovy.groovuinoml.dsl

import io.github.mosser.arduinoml.kernel.behavioral.EDGE
import io.github.mosser.arduinoml.kernel.behavioral.TimeUnit
import org.codehaus.groovy.control.CompilerConfiguration
import org.codehaus.groovy.control.customizers.SecureASTCustomizer
import io.github.mosser.arduinoml.kernel.structural.SIGNAL

class GroovuinoMLDSL {
	private GroovyShell shell
	private CompilerConfiguration configuration
	private GroovuinoMLBinding binding
	private GroovuinoMLBasescript basescript
	
	GroovuinoMLDSL() {
		binding = new GroovuinoMLBinding()
		binding.setGroovuinoMLModel(new GroovuinoMLModel(binding));
		configuration = getDSLConfiguration()
		configuration.setScriptBaseClass("main.groovy.groovuinoml.dsl.GroovuinoMLBasescript")
		shell = new GroovyShell(configuration)
		
		binding.setVariable("high", SIGNAL.HIGH)
		binding.setVariable("low", SIGNAL.LOW)
		// edge events: 'when button becomes pressed' holds once, when the button has just been pushed
		binding.setVariable("pressed", EDGE.RISING)
		binding.setVariable("released", EDGE.FALLING)
		// exception throwing: 'actuator "red" pin 12 signals errors' (also accepted with quotes: signals "errors")
		binding.setVariable("errors", "errors")
		setupUnits()
	}

	// temporal transitions: 800.ms, 2.s, 0.5.s are Delays, thanks to properties added to every number
	private static void setupUnits() {
		ExpandoMetaClass.enableGlobally() // so that the properties added to Number are seen by Integer, BigDecimal...
		Number.metaClass.getMs = { -> new Delay((Number) delegate, TimeUnit.ms) }
		Number.metaClass.getS = { -> new Delay((Number) delegate, TimeUnit.s) }
	}
	
	private static CompilerConfiguration getDSLConfiguration() {
		def secure = new SecureASTCustomizer()
		secure.with {
			//disallow closure creation
			closuresAllowed = false
			//disallow method definitions
			methodDefinitionAllowed = true
			//empty white list => forbid imports
			importsWhitelist = [
				'java.lang.*'
			]
			staticImportsWhitelist = []
			staticStarImportsWhitelist= []
			//language tokens disallowed
//			tokensBlacklist= []
			//language tokens allowed
			tokensWhitelist= []
			//types allowed to be used  (including primitive types)
			// BigDecimal: decimal delays such as 0.5.s
			constantTypesClassesWhiteList= [
				int, Integer, Number, Integer.TYPE, String, Object, BigDecimal
			]
			//classes who are allowed to be receivers of method calls
			receiversClassesWhiteList= [
				int, Number, Integer, String, Object, BigDecimal
			]
		}
		
		def configuration = new CompilerConfiguration()
		configuration.addCompilationCustomizers(secure)
		
		return configuration
	}
	
	GroovuinoMLModel getModel() {
		return binding.getGroovuinoMLModel()
	}

	void eval(File scriptFile) {
		Script script = shell.parse(scriptFile)
		
		binding.setScript(script)
		script.setBinding(binding)
		
		try {
			script.run()
		} catch (MissingPropertyException e) {
			StackTraceElement location = e.getStackTrace().find { it.getFileName() == scriptFile.getName() }
			String where = location ? " (${scriptFile.getName()}, line ${location.getLineNumber()})" : ""
			if (e.getType() != null && Number.isAssignableFrom(e.getType())) {
				// a delay with a wrong unit, such as 3.sec
				throw new IllegalArgumentException("Unknown time unit '${e.getProperty()}'${where}: expected ms or s (e.g. 800.ms, 2.s)", e)
			}
			// an identifier (sensor, actuator, state...) used without being declared
			throw new IllegalArgumentException("Unknown identifier '${e.getProperty()}'${where}: sensors, actuators and states must be declared before being used", e)
		}
	}
}
