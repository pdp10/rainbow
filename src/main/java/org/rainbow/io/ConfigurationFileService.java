package org.rainbow.io;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.rainbow.data.Access;
import org.rainbow.data.Configuration;
import org.rainbow.data.Id;
import org.rainbow.data.NoPreemptiveResource;
import org.rainbow.data.PreemptiveResource;
import org.rainbow.data.Resource;
import org.rainbow.data.SimulatedProcess;
import org.rainbow.config.InputControl;
import org.rainbow.language.Language;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * UI-independent persistence service for reading and writing Rainbow
 * configurations (XML, HTML export, and legacy FCS import).
 */
public class ConfigurationFileService {

	/**
	 * Creates a new configuration persistence service.
	 */
	public ConfigurationFileService() {
	}

	/**
	 * Loads and validates a simulation configuration from an XML file.
	 *
	 * @param file source XML configuration file
	 * @return the parsed {@link Configuration}
	 * @throws IOException if the file does not exist, cannot be read, or contains invalid data
	 */
	public Configuration loadXml(File file) throws IOException {
		if (file == null || !file.isFile()) {
			throw new IOException("Configuration file does not exist.");
		}
		int lastId = Id.getCurrentId();
		Id.resetCounter();
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			DocumentBuilder builder = factory.newDocumentBuilder();
			Document doc = builder.parse(file);
			doc.getDocumentElement().normalize();

			String schedulingPolicy = textOf(doc, "schedulingPolicy");
			if (InputControl.isSchedulingPolicyWrong(schedulingPolicy)) {
				throw new IOException("Scheduling policy is not valid: " + schedulingPolicy);
			}
			String assignmentPolicy = textOf(doc, "assignmentPolicy");
			if (InputControl.isAssignmentPolicyWrong(assignmentPolicy)) {
				throw new IOException("Assignment policy is not valid: " + assignmentPolicy);
			}
			String tsStr = textOf(doc, "timeSlice");
			if (InputControl.isQuantumWrong(tsStr)) {
				throw new IOException("Time slice is not valid: " + tsStr);
			}
			int timeSlice = Integer.parseInt(tsStr);
			boolean icpp = Boolean.parseBoolean(textOf(doc, "icpp"));

			ArrayList<SimulatedProcess> processes = new ArrayList<SimulatedProcess>();
			NodeList procNodes = doc.getElementsByTagName("process");
			for (int i = 0; i < procNodes.getLength(); i++) {
				Node node = procNodes.item(i);
				if (node.getNodeType() != Node.ELEMENT_NODE) {
					continue;
				}
				Element el = (Element) node;
				String name = childText(el, "name");
				String at = childText(el, "activationTime");
				String et = childText(el, "executionTime");
				String prio = childText(el, "basePriority");

				for (SimulatedProcess existing : processes) {
					if (existing.getName().equals(name)) {
						throw new IOException("Duplicate process name: " + name);
					}
				}
				if (InputControl.isProcessWrong(at, et, prio)) {
					throw new IOException("Invalid process parameters for: " + name);
				}
				processes.add(new SimulatedProcess(
						name, Integer.parseInt(at), Integer.parseInt(et), Integer.parseInt(prio)));
			}

			ArrayList<Resource> resources = new ArrayList<Resource>();
			NodeList resNodes = doc.getElementsByTagName("resource");
			for (int i = 0; i < resNodes.getLength(); i++) {
				Node node = resNodes.item(i);
				if (node.getNodeType() != Node.ELEMENT_NODE) {
					continue;
				}
				Element el = (Element) node;
				String name = childText(el, "name");
				String preemptive = childText(el, "preemptive");
				String mult = childText(el, "multiplicity");
				String ceil = childText(el, "ceilingPriority");

				for (Resource existing : resources) {
					if (existing.getName().equals(name)) {
						throw new IOException("Duplicate resource name: " + name);
					}
				}
				if ("true".equals(preemptive)) {
					if (InputControl.isPreemptiveResourceWrong(mult)) {
						throw new IOException("Invalid preemptive resource: " + name);
					}
					resources.add(new PreemptiveResource(name, Integer.parseInt(mult)));
				} else if ("false".equals(preemptive)) {
					if (InputControl.isNoPreemptiveResourceWrong(mult, ceil)) {
						throw new IOException("Invalid non-preemptive resource: " + name);
					}
					resources.add(new NoPreemptiveResource(
							name, Integer.parseInt(mult), Integer.parseInt(ceil)));
				} else {
					throw new IOException("Invalid preemptive flag for resource: " + name);
				}
			}

			NodeList accessNodes = doc.getElementsByTagName("access");
			for (int i = 0; i < accessNodes.getLength(); i++) {
				Node node = accessNodes.item(i);
				if (node.getNodeType() != Node.ELEMENT_NODE) {
					continue;
				}
				Element el = (Element) node;
				String pName = childText(el, "processName");
				String rName = childText(el, "resourceName");
				String reqTime = childText(el, "requestTime");
				String reqDur = childText(el, "requestDuration");

				SimulatedProcess targetProc = null;
				for (SimulatedProcess p : processes) {
					if (p.getName().equals(pName)) {
						targetProc = p;
						break;
					}
				}
				Resource targetRes = null;
				for (Resource r : resources) {
					if (r.getName().equals(rName)) {
						targetRes = r;
						break;
					}
				}
				if (targetProc == null || targetRes == null) {
					throw new IOException("Access references unknown process or resource: "
							+ pName + " -> " + rName);
				}
				if (InputControl.isAccessWrong(
						String.valueOf(targetProc.getActivationTime()),
						String.valueOf(targetProc.getExecutionTime()),
						reqTime, reqDur)) {
					throw new IOException("Invalid access timing for " + pName + " -> " + rName);
				}
				if (!targetProc.addNewAccessRequest(
						targetRes, Integer.parseInt(reqTime), Integer.parseInt(reqDur))) {
					throw new IOException("Conflicting access for " + pName + " -> " + rName);
				}
			}

			Configuration conf = new Configuration(
					assignmentPolicy, schedulingPolicy, processes, resources, timeSlice);
			conf.setICPP(icpp);
			return conf;
		} catch (IOException e) {
			Id.setCurrentId(lastId);
			throw e;
		} catch (Exception e) {
			Id.setCurrentId(lastId);
			throw new IOException("Failed to parse configuration file: " + file.getName(), e);
		}
	}

	/**
	 * Writes a simulation configuration to an XML file.
	 *
	 * @param configuration configuration to serialize
	 * @param file          destination XML file
	 * @throws IOException              if an I/O error occurs while writing
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public void saveXml(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		ArrayList<SimulatedProcess> processes = configuration.getProcesses();
		ArrayList<Resource> resources = configuration.getResources();
		try (Writer output = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), StandardCharsets.UTF_8))) {
			output.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n\n");
			output.write("<!--\n");
			output.write("  This is a configuration file exported by using the software Rainbow.\n");
			output.write("  Created on: " + Calendar.getInstance().getTime().toString() + "\n");
			output.write("-->\n\n\n");

			output.write("<configuration>\n");
			output.write("      <schedulingPolicy>" + escapeXml(configuration.getSchedulingPolicy())
					+ "</schedulingPolicy>\n");
			output.write("      <assignmentPolicy>" + escapeXml(configuration.getAssignmentPolicy())
					+ "</assignmentPolicy>\n");
			output.write("      <timeSlice>" + configuration.getTimeSlice() + "</timeSlice>\n");
			output.write("      <icpp>" + configuration.isICPP() + "</icpp>\n");
			output.write("  <processes>\n");
			for (SimulatedProcess p : processes) {
				output.write("      <process>\n");
				output.write("          <name>" + escapeXml(p.getName()) + "</name>\n");
				output.write("          <activationTime>" + p.getActivationTime() + "</activationTime>\n");
				output.write("          <executionTime>" + p.getExecutionTime() + "</executionTime>\n");
				output.write("          <basePriority>" + p.getInitialPriority() + "</basePriority>\n");
				output.write("      </process>\n");
			}
			output.write("  </processes>\n");
			output.write("  <resources>\n");
			for (Resource r : resources) {
				boolean preemptive = r instanceof PreemptiveResource;
				output.write("      <resource>\n");
				output.write("          <name>" + escapeXml(r.getName()) + "</name>\n");
				output.write("          <preemptive>" + preemptive + "</preemptive>\n");
				output.write("          <multiplicity>" + r.getMultiplicity() + "</multiplicity>\n");
				if (preemptive) {
					output.write("          <ceilingPriority>--</ceilingPriority>\n");
				} else {
					NoPreemptiveResource npr = (NoPreemptiveResource) r;
					output.write("          <ceilingPriority>" + npr.getCeilingPriority()
							+ "</ceilingPriority>\n");
				}
				output.write("      </resource>\n");
			}
			output.write("  </resources>\n");
			output.write("  <accesses>\n");
			for (SimulatedProcess p : processes) {
				for (Access access : p.getAccessesList()) {
					output.write("      <access>\n");
					output.write("          <processName>" + escapeXml(p.getName()) + "</processName>\n");
					output.write("          <resourceName>" + escapeXml(access.getResource().getName())
							+ "</resourceName>\n");
					output.write("          <requestTime>" + access.getRequestTime() + "</requestTime>\n");
					output.write("          <requestDuration>" + access.getDuration()
							+ "</requestDuration>\n");
					output.write("      </access>\n");
				}
			}
			output.write("  </accesses>\n");
			output.write("</configuration>\n\n\n<!-- end file -->\n");
		}
	}

	/**
	 * Exports a formatted HTML summary of the simulation configuration.
	 *
	 * @param configuration configuration to export
	 * @param file          destination HTML file
	 * @throws IOException              if an I/O error occurs while writing
	 * @throws IllegalArgumentException if {@code configuration} or {@code file} is {@code null}
	 */
	public void exportHtml(Configuration configuration, File file) throws IOException {
		if (configuration == null || file == null) {
			throw new IllegalArgumentException("configuration and file must not be null");
		}
		ArrayList<SimulatedProcess> processes = configuration.getProcesses();
		ArrayList<Resource> resources = configuration.getResources();
		try (Writer output = new BufferedWriter(new OutputStreamWriter(
				new FileOutputStream(file), StandardCharsets.UTF_8))) {
			output.write("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">");
			output.write("<title>Rainbow Configuration Summary</title>");
			output.write("<style>body{font-family:sans-serif;margin:24px;background:#f8fafc;color:#1e293b;}"
					+ "table{border-collapse:collapse;width:100%;margin-bottom:24px;background:#fff;}"
					+ "th,td{border:1px solid #cbd5e1;padding:8px 12px;text-align:left;}"
					+ "th{background:#e2e8f0;}</style></head><body>");
			output.write("<h2>" + escapeXml(Language.getPolicies()) + "</h2><ul>");
			output.write("<li><b>" + escapeXml(Language.getSchedulingPolicy()) + ":</b> "
					+ escapeXml(configuration.getSchedulingPolicy()) + "</li>");
			output.write("<li><b>" + escapeXml(Language.getAssignmentPolicy()) + ":</b> "
					+ escapeXml(configuration.getAssignmentPolicy()) + "</li>");
			output.write("<li><b>" + escapeXml(Language.getQuantum()) + ":</b> "
					+ configuration.getTimeSlice() + "</li>");
			output.write("<li><b>" + escapeXml(Language.getICPPTT()) + ":</b> "
					+ configuration.isICPP() + "</li></ul>");

			output.write("<h3>" + escapeXml(Language.getProcessParameters()) + "</h3><table><tr><th>"
					+ escapeXml(Language.getName()) + "</th><th>"
					+ escapeXml(Language.getActivationTime()) + "</th><th>"
					+ escapeXml(Language.getExecutionTime()) + "</th><th>"
					+ escapeXml(Language.getBasePriority()) + "</th></tr>");
			for (SimulatedProcess p : processes) {
				output.write("<tr><td>" + escapeXml(p.getName()) + "</td><td>"
						+ p.getActivationTime() + "</td><td>"
						+ p.getExecutionTime() + "</td><td>"
						+ p.getInitialPriority() + "</td></tr>");
			}
			output.write("</table>");

			output.write("<h3>" + escapeXml(Language.getResourceParameters()) + "</h3><table><tr><th>"
					+ escapeXml(Language.getName()) + "</th><th>"
					+ escapeXml(Language.getPreemptive()) + "</th><th>"
					+ escapeXml(Language.getMultiplicity()) + "</th><th>"
					+ escapeXml(Language.getCeilingPriority()) + "</th></tr>");
			for (Resource r : resources) {
				boolean preemptive = r instanceof PreemptiveResource;
				String ceiling = preemptive
						? "--"
						: String.valueOf(((NoPreemptiveResource) r).getCeilingPriority());
				output.write("<tr><td>" + escapeXml(r.getName()) + "</td><td>"
						+ preemptive + "</td><td>"
						+ r.getMultiplicity() + "</td><td>"
						+ ceiling + "</td></tr>");
			}
			output.write("</table>");

			output.write("<h3>" + escapeXml(Language.getAccessParameters()) + "</h3><table><tr><th>"
					+ escapeXml(Language.getProcess()) + "</th><th>"
					+ escapeXml(Language.getResource()) + "</th><th>"
					+ escapeXml(Language.getRequestTime()) + "</th><th>"
					+ escapeXml(Language.getRequestDuration()) + "</th></tr>");
			for (SimulatedProcess p : processes) {
				for (Access a : p.getAccessesList()) {
					output.write("<tr><td>" + escapeXml(p.getName()) + "</td><td>"
							+ escapeXml(a.getResource().getName()) + "</td><td>"
							+ a.getRequestTime() + "</td><td>"
							+ a.getDuration() + "</td></tr>");
				}
			}
			output.write("</table></body></html>");
		}
	}

	/**
	 * Imports a legacy serialized binary {@code .fcs} configuration file.
	 *
	 * @param file source {@code .fcs} file
	 * @return the deserialized {@link Configuration}
	 * @throws IOException if the file does not exist or cannot be deserialized
	 */
	public Configuration importFcs(File file) throws IOException {
		if (file == null || !file.isFile()) {
			throw new IOException("FCS file does not exist.");
		}
		try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
			return (Configuration) in.readObject();
		} catch (ClassNotFoundException e) {
			throw new IOException("Corrupted FCS configuration file.", e);
		}
	}

	private static String textOf(Document doc, String tagName) throws IOException {
		NodeList nodes = doc.getElementsByTagName(tagName);
		if (nodes.getLength() == 0 || nodes.item(0).getFirstChild() == null) {
			throw new IOException("Missing XML element: " + tagName);
		}
		return nodes.item(0).getFirstChild().getNodeValue();
	}

	private static String childText(Element parent, String tagName) throws IOException {
		NodeList nodes = parent.getElementsByTagName(tagName);
		if (nodes.getLength() == 0 || nodes.item(0).getFirstChild() == null) {
			throw new IOException("Missing XML element: " + tagName);
		}
		return nodes.item(0).getFirstChild().getNodeValue();
	}

	private static String escapeXml(String s) {
		if (s == null) {
			return "";
		}
		return s.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;");
	}
}
