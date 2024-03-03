/*****************************************************************************
				Tejas Simulator
------------------------------------------------------------------------------------------------------------

   Copyright 2010 Indian Institute of Technology, Delhi
   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
------------------------------------------------------------------------------------------------------------

	Contributors:  Moksh Upadhyay
 *****************************************************************************/
package memorysystem;

import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.GlobalClock;
import generic.PortRequestType;
import generic.PortType;
import generic.RequestType;
import generic.SimulationElement;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.TreeSet;
import java.util.*;

import main.ArchitecturalComponent;
import memorysystem.coherence.Coherence;
import memorysystem.nuca.NucaCache;
import memorysystem.nuca.NucaCache.NucaType;
import memorysystem.prefetcher.Power4Prefetcher;
import memorysystem.prefetcher.Prefetcher;
import misc.Util;
import net.NocInterface;
import pipeline.outoforder.OutOrderCoreMemorySystem;
import pipeline.outoforder.OutOrderExecutionEngine;
import pipeline.outoforder.ReorderBuffer;
import config.CacheConfig;
import config.CacheConfig.EvictionPolicy;
import config.CacheConfig.PrefetcherType;
import config.CacheConfig.WritePolicy;
import config.CacheDataType;
import config.CacheEnergyConfig;
import config.EnergyConfig;
import config.SystemConfig;
import config.CoreConfig;
import dram.MainMemoryDRAMController;

public class Cache extends SimulationElement {
	/* cache parameters */
	public CoreMemorySystem containingMemSys;
	public int numPartitions;
	protected int blockSize; // in bytes //having a different blocksize for each partition is tricky, as it has an effect on MSHR design
	public int blockSizeBits; // in bits
	public int assoc[];
	protected int assocBits[]; // in bits
	protected int size[]; // MegaBytes
	public int numLines[];
	protected int numLinesBits[];
	public int numSetsBits[];
	protected long timestamp;
	protected int numLinesMask[];
	public int numReadPorts[];
	public int numWritePorts[];
	public int numReadWritePorts[];
	public int readLatency[];
	public int writeLatency[];
	public int readOccupancy[];
	public int writeOccupancy[];
	public long portBusyUntil[][][];

	public Coherence mycoherence;
	public Prefetcher myprefetcher;
	public int AMAT;

	// public CacheType levelFromTop;
	public boolean isLastLevel; // Tells whether there are any more levels of
								// cache
	public CacheConfig.WritePolicy writePolicy; // WRITE_BACK or WRITE_THROUGH
	public CacheConfig.EvictionPolicy evictionPolicy; // LRU or CALRU
	public String nextLevelName; // Name of the next level cache according to
									// the configuration file
	public ArrayList<Cache> prevLevel = new ArrayList<Cache>(); // Points
																// towards the
																// previous
																// level in the
																// cache
																// hierarchy
	public Cache nextLevel; // Points towards the next level in the cache
							// hierarchy
	public CacheLine lines[][];
	
	public static boolean toCountCompulsoryMisses = true;
	public TreeSet<Long> addressesAccessedSoFar;
	public long numberOfCompulsoryMisses;

	public long noOfRequests;
	public long noOfAccesses;
	public long noOfResponsesReceived;
	public long noOfResponsesSent;
	public long noOfWritesForwarded;
	public long noOfWritesReceived;
	public long hits[];
	public long misses[];
	public long halfmisses;
	public long combinedWrites;
	public long evictions[];
	public boolean debug = false;
	public NucaType nucaType;
	public long invalidAccesses = 0;
	public long sr_st_mig=0;
	public long st_sr_mig=0;
	public long sramplaced=0;
	public long sttramplaced=0;
	public long criticalhits=0;
	public long noncriticalhits=0;
	public long incomingWriteBufferHits[];
	public int set_No;
	public String msg;
    public String msg1;
    public String msg2;
    public int foundIn =-1; //Default value for foundIn 
    public Boolean cachereadmiss=false;
	public Boolean cachewritemiss=false;
	public Boolean srammigrate=false;
	public Boolean sttrammigrate=false;
	public Boolean toplaceline=false;
	public Boolean directorywritehit=false;
	public Boolean cond1=false;
	public Boolean cond2=false;
	public Boolean cond3=false;
	public Boolean cond4=false;
	public String evict_cond;
	public String reason;
	public String cond;
    CacheEnergyConfig energy;
//energy calculation stats variables
    public static long numReadL1=0;
    public static long numWriteL1=0;
    public static long numReadL2=0;//number of L1 misses.
    public static long numWriteL2=0;
    public static long p0WriteHit=0;
    public static long p0ReadHit=0;
    public static long p1WriteHit=0;
    public static long p1ReadHit=0;
    public static long p1WriteMiss=0;
    public static long l2WriteHit=0;
    public static long p0p1Migration=0;
    public static long p1p0Migration=0;
    public static long p0p1Eviction=0;
    public static long l2p0NewLine=0;
    public static long l2p1NewLine=0;
    public static long l3l2NewLine=0;
	public String cacheName;
	public DeadWriteRPWTable CharacterisationTable;

	public void createLinkToNextLevelCache(Cache nextLevelCache) {
		this.nextLevel = nextLevelCache;
		this.nextLevel.prevLevel.add(this);
	}

	public CacheConfig cacheConfig;
	public int id;

	protected MSHR mshr;
	public boolean isBusy(long addr) {
		return mshr.isMSHRFull(addr);
	}
	public boolean isBusy(long addr, long PC) {
		int partitionToPlaceLine = whichPartitionToPlaceLine(addr, PC);
		return (mshr.isMSHRFull(addr)
				|| partitionToPlaceLine != -1 && incomingWriteBuffer != null && incomingWriteBuffer[partitionToPlaceLine].isFull());
	}
	
	private int maximumNumberOfOutstandingWrites;
	protected int numberOfOutstandingWrites;
	public int[] binCountWriteIntensive;
	public int[] binCountReadsperWrite;
	public int[] binCountCriticality;
	private int[] globalSlack;
	private int[] instructionSerialNumber;
	private int numLinesInSlackTableb;
	public int totalNumLinesCharacterised;
	
	public void incrementNumberOfOutstandingWrites()
	{
		numberOfOutstandingWrites++;
	}
	public boolean canCacheAcceptWriteRequest()
	{
		return (numberOfOutstandingWrites < maximumNumberOfOutstandingWrites);
	}
	
	public Cache(String cacheName, int id, CacheConfig cacheParameters,
			CoreMemorySystem containingMemSys) {
		
		super(cacheParameters.portType,
				cacheParameters.getReadPorts(0),
				cacheParameters.getWritePorts(0),
				cacheParameters.getReadWritePorts(0),
				cacheParameters.getPortReadOccupancy(0) * cacheParameters.stepSize,
				cacheParameters.getPortWriteOccupancy(0) * cacheParameters.stepSize,
				cacheParameters.getReadLatency(0) * cacheParameters.stepSize,
				cacheParameters.getWriteLatency(0) * cacheParameters.stepSize,
				cacheParameters.operatingFreq);
		// add myself to the global cache list
		if(cacheParameters.isDirectory==true) {
			ArchitecturalComponent.coherences.add((Coherence) this);
		} else {
			MemorySystem.addToCacheList(cacheName, this);
			
			if(containingMemSys==null) {
				ArchitecturalComponent.sharedCaches.add(this);
			}
			
			ArchitecturalComponent.caches.add(this);
		}
		
		numPartitions = cacheParameters.numPartitions;
		
		if(cacheParameters.prefetcherType == PrefetcherType.Power4)
		{
			this.myprefetcher = new Power4Prefetcher(this);
		}		
		
		this.AMAT = cacheParameters.AMAT;

		if (cacheParameters.collectWorkingSetData == true) {
			workingSet = new TreeSet<Long>();
			workingSetChunkSize = cacheParameters.workingSetChunkSize;
		}

		this.containingMemSys = containingMemSys;

		// set the parameters
		this.blockSize = cacheParameters.getBlockSize();
		this.blockSizeBits = Util.logbase2(blockSize);
		this.assoc = new int[numPartitions];
		this.size = new int[numPartitions];
		this.assocBits = new int[numPartitions];
		this.numLines = new int[numPartitions];
		this.numLinesMask = new int[numPartitions];
		this.numLinesBits = new int[numPartitions];
		this.numSetsBits = new int[numPartitions];
		this.numReadPorts = new int[numPartitions];
		this.numWritePorts = new int[numPartitions];
		this.numReadWritePorts = new int[numPartitions];
		this.readLatency = new int[numPartitions];
		this.writeLatency = new int[numPartitions];
		this.readOccupancy = new int[numPartitions];
		this.writeOccupancy = new int[numPartitions];
		this.portBusyUntil = new long[numPartitions][][];
		for(int i = 0; i < numPartitions; i++)
		{			
			this.assoc[i] = cacheParameters.getAssoc(i);
			this.size[i] = cacheParameters.getSize(i);
			this.assocBits[i] = Util.logbase2(assoc[i]);
			this.numLines[i] = getNumLines(i);
			this.numLinesMask[i] = numLines[i] - 1;
			this.numLinesBits[i] = Util.logbase2(numLines[i]);
			this.numSetsBits[i] = numLinesBits[i] - assocBits[i];
			this.numReadPorts[i] = cacheParameters.getReadPorts(i);
			this.numWritePorts[i] = cacheParameters.getWritePorts(i);
			this.numReadWritePorts[i] = cacheParameters.getReadWritePorts(i);
			this.readLatency[i] = (int) (cacheParameters.readLatency[i]*cacheParameters.stepSize);
			this.writeLatency[i] = (int) (cacheParameters.writeLatency[i]*cacheParameters.stepSize);
			this.readOccupancy[i] = (int) (cacheParameters.getPortReadOccupancy(i)*cacheParameters.stepSize);
			this.writeOccupancy[i] = (int) (cacheParameters.getPortWriteOccupancy(i)*cacheParameters.stepSize);
			this.portBusyUntil[i] = new long[3][];
			this.portBusyUntil[i][0] = new long[cacheParameters.getReadPorts(i)];
			this.portBusyUntil[i][1] = new long[cacheParameters.getWritePorts(i)];
			this.portBusyUntil[i][2] = new long[cacheParameters.getReadWritePorts(i)];			
		}

		this.writePolicy = cacheParameters.getWritePolicy();
		this.evictionPolicy = cacheParameters.evictionPolicy;

		this.cacheConfig = cacheParameters;
		if (this.containingMemSys == null) {
			// Use the core memory system of core 0 for all the shared caches.
			this.isSharedCache = true;
			// this.containingMemSys =
			// ArchitecturalComponent.getCore(0).getExecEngine().getCoreMemorySystem();
		}

		if (cacheParameters.nextLevel == "") {
			this.isLastLevel = true;
		} else {
			this.isLastLevel = false;
		}

		this.cacheName = cacheName;
		this.id = id;

		this.nextLevelName = cacheParameters.getNextLevel();
		// this.enforcesCoherence = cacheParameters.isEnforcesCoherence();

		this.timestamp = 0;
		this.noOfRequests = 0;
		noOfAccesses = 0;
		noOfResponsesReceived = 0;
		noOfResponsesSent = 0;
		noOfWritesForwarded = 0;
		noOfWritesReceived = 0;
		this.hits = new long[numPartitions];
		this.misses = new long[numPartitions];
		this.halfmisses = 0;
		this.combinedWrites = 0;
		this.evictions = new long[numPartitions];
		// make the cache
		makeCache(cacheParameters.isDirectory);

		this.mshr = new MSHR(cacheConfig.mshrSize, blockSizeBits, this);
		maximumNumberOfOutstandingWrites = cacheConfig.mshrSize;

		this.nucaType = cacheParameters.nucaType;

		energy = cacheParameters.power;

		eventsWaitingOnMSHR = new LinkedList<AddressCarryingEvent>();
		
		if(toCountCompulsoryMisses)
		{
			addressesAccessedSoFar = new TreeSet<Long>();
			numberOfCompulsoryMisses = 0;
		}
		
		halfmissList = new ArrayList<Event>();
		
		if(this.isL1cache() && numPartitions == 2)
		{
			incomingWriteBuffer = new LineBuffer[2];
			incomingWriteBuffer[0] = new LineBuffer(cacheParameters.p0IncomingWriteBufferSize);
			incomingWriteBuffer[1] = new LineBuffer(cacheParameters.p1IncomingWriteBufferSize);
			incomingWriteBufferHits = new long[2];
		}
		
		blockAddressesPrefetched = new HashMap<Long,Boolean>();
		
		if(this.isL1cache()&&this.containingMemSys.coreID==0 && this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
		{
			CharacterisationTable = new DeadWriteRPWTable();
			binCountWriteIntensive = new int[101];
			binCountReadsperWrite = new int[101];
			binCountCriticality = new int[101];
			deadCount=0;
			notDeadCount=0;
			totalNumLinesCharacterised=0;
	        String slackSNumfilePath = this.containingMemSys.core.getCoreConfig().slackTraceFilePath;
	        try {
				reader = new BufferedReader(new FileReader(slackSNumfilePath));
			} catch (FileNotFoundException e) {
				e.printStackTrace();
			}
	        String line;
	        try {
	        	globalSlack = new int[3000000]; //max lines in cactu = 2714133
	        	instructionSerialNumber = new int[3000000];
	        	numLinesInSlackTableb=0;
				while ((line = reader.readLine()) != null) 
				{						
					// Split the line into parts based on comma
					String[] parts = line.split(",");
					//System.out.println(parts.length);
					// Check if the instruction serial number matches the target
					if (parts.length == 2) {
						globalSlack[numLinesInSlackTableb] = Integer.parseInt(parts[1]);
						//long loadNumber = Integer.parseInt(parts[1]);
						instructionSerialNumber[numLinesInSlackTableb] = Integer.parseInt(parts[0]);
					}
					numLinesInSlackTableb++;
				}
				reader.close();
			} catch (NumberFormatException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
			catch (IOException e) {
				// TODO Auto-generated catch block
				e.printStackTrace();
			}
		}
	}


	public void setCoherence(Coherence c) {
		this.mycoherence = c;
	}

	private boolean printCacheDebugMessages = false;

	//request (read or write or line-forward from another cache)
	//	- read (*reads++)
	//		- line found in cache (hits++)
	//		- line not in cache
	//			- entry exists in MSHR for same addr (halfmisses++)
	//			- no MSHR entry (misses++)
	//	- write (*writes++)
	//		- line found in cache (hits++)
	//		- line not in cache
	//			- entry exists in MSHR for same addr (halfmisses++)
	//				- latest MSHR entry for that addr is a write (combinedWrites++)
	//			- no MSHR entry (misses++)
	ArrayList<Event> halfmissList;
	private BufferedReader reader;
	public void handleEvent(EventQueue eventQ, Event e) {
		AddressCarryingEvent event = (AddressCarryingEvent) e;
		printCacheDebugMessage(event);

		long addr = ((AddressCarryingEvent) event).getAddress();
		RequestType requestType = event.getRequestType();
		long sNum = event.getsNum();
		int fin = event.getFoundIn();
		/*if(e.serializationID==402319){
			
			System.out.println("current time="+GlobalClock.currentTime);
			System.out.println("event time="+event.getEventTime());
			System.out.println("event address="+addr);
			System.out.println("request type="+requestType);
		}*/
		//String msg = "@handle event"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"sl.no.-"+sNum+"\n";
		//ReorderBuffer.writelog(msg);
		noOfAccesses++;
		int Partition = event.partitionIndex;
		if(this.isL1cache() && requestType==RequestType.Cache_Read && Partition == 0)
		{
			numReadL1++;
		}
		if(this.isL1cache() && requestType==RequestType.Cache_Write && Partition == 0)
		{
			numWriteL1++;
		}
		if(this.isL2cache() && requestType==RequestType.Cache_Write)
		{
			numWriteL2++;
		}
		if(this.isL2cache() && requestType==RequestType.Cache_Read)
		{
			numReadL2++;
		}
		if (requestType == RequestType.Cache_Write) {
			numberOfOutstandingWrites--;
		}
		
		if(mshr.isAddrInMSHR(addr) && 
			(requestType==RequestType.Cache_Read || requestType==RequestType.Cache_Write || requestType==RequestType.EvictCacheLine)) {
			if(requestType==RequestType.Cache_Read || requestType==RequestType.Cache_Write)
			{
				halfmisses++;
				noOfRequests++;
//				if(this.cacheName.contains("L1"))
//				{
//					System.out.println("half miss event added to mshr : " + e.serializationID);
//					halfmissList.add(event);
//					if(event.serializationID == 4385)
//					{
//						System.out.println(event.serializationID);
//					}
//				}
			}
			mshr.addToMSHR(event);
			return;
		}

		switch (event.getRequestType()) {
			case Cache_Read:
			case Cache_Write: {
				noOfRequests++;
				handleAccess(addr, requestType, event);
				break;
			}
			
			case Mem_Response: {
				if(this.isL1cache() && numPartitions == 2 && ((AddressCarryingEvent) event).partitionIndex==1)
				{
					incomingWriteBuffer[1].removeFromLineBuffer(getLineAddress(addr));
				}
				handleMemResponse(event);
				break;
			}
			
			case Cache_Line_Migrate_Partition: {
				if(this.isL1cache() && numPartitions == 2 && ((AddressCarryingEvent) event).partitionIndex==0)
				{
					incomingWriteBuffer[0].removeFromLineBuffer(getLineAddress(addr));
				}
				if(this.isL1cache() && numPartitions == 2 && ((AddressCarryingEvent) event).partitionIndex==1)
				{
					incomingWriteBuffer[1].removeFromLineBuffer(getLineAddress(addr));
				}
				fillAndSatisfyRequests(addr, ((AddressCarryingEvent) event).partitionIndex,fin, ((AddressCarryingEvent) event).PC);
				break;
			}
	
			case EvictCacheLine: {
				updateStateOfCacheLine(addr, MESI.INVALID);
				break;
			}
			
			case AckEvictCacheLine: {
				processEventsInMSHR(addr);
				break;
			}
	
			case DirectoryCachelineForwardRequest: {
				noOfRequests++;
				handleDirectoryCachelineForwardRequest(addr, (Cache) (((AddressCarryingEvent) event).getPayloadElement()));
				break;
			}
	
			case DirectorySharedToExclusive: {
				handleDirectorySharedToExclusive(addr);
				break;
			}
			
			case AckDirectoryWriteHit: {
				handleAckDirectoryWriteHit(event);
				break;
			}
		}
	}

	protected void handleAckDirectoryWriteHit(AddressCarryingEvent event) {
		//This function just ensures that the writeHit event gets a line
		long addr = event.getAddress();
		boolean linePresent = false;
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			if(accessValid(addr, partitionIndex)!=null)
			{
				linePresent = true;
				break;
			}
		}
		if(linePresent == false) {
			misc.Error.showErrorAndExit("Ack write hit expects cache line");
			// writehit expects a line to be present
			if(isThereAnUnlockedOrInvalidEntryInCacheSet(addr)) {
				fillAndSatisfyRequests(addr, whichPartitionToPlaceLine(addr, -1),0, -1); //TODO PC not set properly assuming hybrid cache will not be a coherent one
				return;
			} else {
				event.setEventTime(event.getEventTime() + 24);
				return;
			}
		} else {
			processEventsInMSHR(addr);
		}
	}

	protected void handleDirectorySharedToExclusive(long addr) {
		boolean linePresent = false;
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			if(accessValid(addr, partitionIndex)!=null)
			{
				linePresent = true;
				break;
			}
		}
		if(linePresent == false)
		{
			// c1 and c2 both have address x
			// both decide to evict at the same time
			// c2's evict reaches directory first. directory asks c1 to change state from shared to exclusive
			// c1 however does not have the line
			noteInvalidState("shared to exclusive for a line that does not exist. addr : " + addr + ". cache : " + this);
		}
		updateStateOfCacheLine(addr, MESI.EXCLUSIVE);
	}

	protected void handleDirectoryCachelineForwardRequest(long addr, Cache cache) {
		AddressCarryingEvent event = new AddressCarryingEvent(
				cache.getEventQueue(), 0, this, cache,
				RequestType.Mem_Response, addr);
		
		updateStateOfCacheLine(addr, MESI.SHARED);

		this.sendEvent(event);
	}

	protected void printCacheDebugMessage(Event event) {
		if (printCacheDebugMessages == true) {
			if (event.getClass() == AddressCarryingEvent.class) {
				System.out.println("CACHE : globalTime = "
						+ GlobalClock.getCurrentTime() + "\teventTime = "
						+ event.getEventTime() + "\t" + event.getRequestType()
						+ "\trequestingElelement = "
						+ event.getRequestingElement() + "\taddress = "
						+ ((AddressCarryingEvent) event).getAddress() + "\t"
						+ this + "\t" + ((AddressCarryingEvent) event).dn_status);
			}
		}
	}
	
	protected void scheduleEventForPartition(AddressCarryingEvent event)
	{
		int partitionIndex = event.partitionIndex;
		
		if(event.getRequestType() == RequestType.Cache_Read)
		{
			int portType = 0;
			int portIndex = 0;
			long portAvailableAt = portBusyUntil[partitionIndex][0][portIndex];
			for(int i = 0; i < numReadPorts[partitionIndex]; i++)
			{
				if(portBusyUntil[partitionIndex][0][i] < portAvailableAt)
				{
					portAvailableAt = portBusyUntil[partitionIndex][0][i];
					portIndex = i;
					portType = 0;
				}
			}
			for(int i = 0; i < numReadWritePorts[partitionIndex]; i++)
			{
				if(portBusyUntil[partitionIndex][2][i] < portAvailableAt)
				{
					portAvailableAt = portBusyUntil[partitionIndex][2][i];
					portIndex = i;
					portType = 2;
				}
			}
			
			if(portAvailableAt < GlobalClock.getCurrentTime())
				portAvailableAt = GlobalClock.getCurrentTime();
			
			portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + readOccupancy[partitionIndex] - readOccupancy[0];//occupancy of first partition has already been spent
			
			event.setEventTime(portAvailableAt + (readLatency[partitionIndex] - readLatency[0]));//latency of first partition has already been spent
			event.getEventQ().addEvent(event);
		}
		else if(event.getRequestType() == RequestType.Cache_Write
				|| event.getRequestType() == RequestType.Mem_Response
				|| event.getRequestType() == RequestType.Cache_Line_Migrate_Partition)
		{
			int portType = 1;
			int portIndex = 0;
			long portAvailableAt = portBusyUntil[partitionIndex][0][portIndex];
			for(int i = 0; i < numWritePorts[partitionIndex]; i++)
			{
				if(portBusyUntil[partitionIndex][0][i] < portAvailableAt)
				{
					portAvailableAt = portBusyUntil[partitionIndex][0][i];
					portIndex = i;
					portType = 1;
				}
			}
			for(int i = 0; i < numReadWritePorts[partitionIndex]; i++)
			{
				if(portBusyUntil[partitionIndex][2][i] < portAvailableAt)
				{
					portAvailableAt = portBusyUntil[partitionIndex][2][i];
					portIndex = i;
					portType = 2;
				}
			}
			
			if(event.getRequestType() == RequestType.Cache_Write)
			{
				portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + writeOccupancy[partitionIndex] - readLatency[partitionIndex];//read latency has already been spent
				event.setEventTime(portAvailableAt + writeLatency[partitionIndex] - readLatency[partitionIndex]);//read latency has already been spent
				//not adding to incomingWriteBuffer here because the full line is not available at this point
			}
			else if(event.getRequestType() == RequestType.Mem_Response)
			{
				portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + writeOccupancy[partitionIndex] - writeLatency[0];//write latency of first partition has already been spent
				event.setEventTime(portAvailableAt + writeLatency[partitionIndex] - writeLatency[0]);//write latency of first partition has already been spent
				incomingWriteBuffer[partitionIndex].addToLineBuffer(getLineAddress(event.getAddress()), event.PC);
			}
			else if(event.getRequestType() == RequestType.Cache_Line_Migrate_Partition)
			{
				portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + writeOccupancy[partitionIndex];
				event.setEventTime(portAvailableAt + writeLatency[partitionIndex]);
				incomingWriteBuffer[partitionIndex].addToLineBuffer(getLineAddress(event.getAddress()), event.PC);
			}
			event.getEventQ().addEvent(event);
		}
	}

	public void handleAccess(long addr, RequestType requestType,
			AddressCarryingEvent event) {
		long sNum = event.getsNum();
		if (requestType == RequestType.Cache_Write) {
			noOfWritesReceived++;
		}
		
		if(toCountCompulsoryMisses
				&& addressesAccessedSoFar.contains(getLineAddress(addr)) == false)
		{
			numberOfCompulsoryMisses++;
			addressesAccessedSoFar.add(getLineAddress(addr));
		}

		int curPartition = event.partitionIndex;
		
		CacheLine cl = null;
		for(int i = curPartition; i >= 0; i--)
		{
			cl = this.accessAndMark(addr, i);
			if(cl != null)
				break;
		}
		//Finding the value of FoundIn for temporal data in Graph.java.Uncomment when dataline hit from which level cache is to be found..
			
			if(!(this.isIcache()) && requestType == RequestType.Cache_Read )
			{	
				if(cl!=null)
				{ 
					long cacheAdd= getLineAddress(addr);
					
						if(this.isL1cache() && curPartition == 0) {
							foundIn = 1; //partition 0
						//	System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr)) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "SRAM");
							if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
							{
								String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "SRAM"+"\n";
								ReorderBuffer.writelog(msg);
							}
						}
						if(this.isL1cache() && curPartition == 1){
							foundIn = 2;//partition 1
						//	System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr))+ "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "STT");
							if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
							{
							String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "STT"+"\n";
							ReorderBuffer.writelog(msg);
						}
						}
						if(this.isL2cache()) {
							foundIn = 3;
							//System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr)) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L2");
							if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
							{
							String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L2"+"\n";
						ReorderBuffer.writelog(msg);
						}	
						}
						if(this.isSharedCache()){
							foundIn = 4;
							//System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr))+ "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L3");
							if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
							{
							String msg = sNum +","+ String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L3"+"\n";
							ReorderBuffer.writelog(msg);
						}
						}
					}
					
				}
			
			
		// IF HIT
		if (cl != null
				|| (this.isL1cache() && numPartitions == 2 && incomingWriteBuffer[0].contains(getLineAddress(addr)))
				|| (this.isL1cache() && numPartitions == 2 && incomingWriteBuffer[1].contains(getLineAddress(addr)))) 
		{
			
			if(this.isL1cache() && requestType == RequestType.Cache_Read && this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
			{
				criticalityCharacterisationUpdates(event, addr);
			}			
			if(cl != null)
				hits[curPartition]++;
			if(this.isL1cache() && numPartitions == 2 && incomingWriteBuffer[0].contains(getLineAddress(addr)))
				incomingWriteBufferHits[0]++;
			if(this.isL1cache() && numPartitions == 2 && incomingWriteBuffer[1].contains(getLineAddress(addr)))
				incomingWriteBufferHits[1]++;
			if(requestType == RequestType.Cache_Write && this.isL1cache() && curPartition==0)
			{
				p0WriteHit++;
			}
			if(requestType == RequestType.Cache_Read && this.isL1cache() && curPartition==0)
			{
				p0ReadHit++;
			}
			if(requestType == RequestType.Cache_Write && this.isL1cache() && curPartition==1)
			{
				p1WriteHit++;
			}
			if(requestType == RequestType.Cache_Read && this.isL1cache() && curPartition==1)
			{
				p1ReadHit++;
			}
			if(requestType == RequestType.Cache_Write && this.isL2cache())
			{
				l2WriteHit++;
			}
			if(this.isL1cache() && curPartition == 0 ) {
				criticalhits++;
			}
			if(this.isL1cache() && curPartition == 1 ) {
				noncriticalhits++;
			}
			if(cl != null)
				cacheHit1(addr, requestType, cl, event, foundIn);//uncomment when foundIn is required & comment cacheHit.
			else
			{
				if(incomingWriteBuffer[0].contains(getLineAddress(addr)))
				{
					CacheLine cl2 = new CacheLine(false);
					cl2.setAddress(addr);
					cl2.setPC(incomingWriteBuffer[0].get(getLineAddress(addr)));
					cacheHit1(addr, requestType, cl2, event, foundIn);//uncomment when foundIn is required & comment cacheHit.
				}
					
				if(incomingWriteBuffer[1].contains(getLineAddress(addr)))
				{
					CacheLine cl2 = new CacheLine(false);
					cl2.setAddress(addr);
					cl2.setPC(incomingWriteBuffer[1].get(getLineAddress(addr)));
					cacheHit1(addr, requestType, cl2, event, foundIn);//uncomment when foundIn is required & comment cacheHit.
				}
			}
				
			if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
			{
				String msg = "@h.access-hit"+"\t"+"line.addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"c.level-"+ this + "\t" + "partition-"+ curPartition + "\t" + "set.no.-"+ set_No+"\n";
				ReorderBuffer.writelog(msg);
			}
				//cacheHit(addr, requestType, cl, event);
			if(this.isL1cache() && numPartitions == 2 && containingMemSys.core.getCoreConfig().APMTrain == true && event.getRequestType() == RequestType.Cache_Read)
			{
				((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.coreReadHit(event.PC, getLineAddress(addr));
			}

			if(this.isL1cache() && numPartitions == 2 && containingMemSys.core.getCoreConfig().APMTrain == true && event.getRequestType() == RequestType.Cache_Write)
			{
				((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.coreWriteHit(event.PC, getLineAddress(addr));
			}
		} 
		else 
		{
//			if(this.isL1cache())
//			{
//				System.out.println("miss : partition " + curPartition);
//			}

			if(this.isL1cache() && curPartition == 1 && requestType == RequestType.Cache_Write )
			{
				p1WriteMiss++;
			}
			misses[curPartition]++;
			if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
			{
			String msg = "@h.access-miss"+"\t"+"line.addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"c.level-"+ this + "\t" + "partition-"+ curPartition + "\n";
			ReorderBuffer.writelog(msg);
			}
			curPartition++;
			if(curPartition < numPartitions)
			{
				event.partitionIndex = curPartition;
				scheduleEventForPartition(event);/* TODO this seems to be a source of error and/ or performance loss in the simulation
				 									* in the case of a write, and a miss in P0, we are sending a request to P1
				 									* we only need to spend P1 read latency to realize that it is a miss (considering the miss in P1 case for this discussion)
				 									* but the event we are sending is a Cache_Write, so P1 write latency will be spent
				 									* request to L2 will therefore be delayed */
				//to correct the double counting of stats
				noOfAccesses--;
				noOfRequests--;
				if(event.getRequestType() == RequestType.Cache_Write)
					noOfWritesReceived--;
				//misses[curPartition]--;
				if(requestType==RequestType.Cache_Read)
				{
				if(this.myprefetcher != null && this.isL1cache() && numPartitions > 1)
				{
					this.myprefetcher.handleMissAtAddress(addr, event.PC);
				}
				}
				//XXX (hybrid-cache) possible optimization:
				//should we wait for a miss in all partitions before we request the lower level, or should we request the lower level earlier?
				//if we know it is a critical line, it is less likely that it will be found in later partitions
			}
			else
			{
				if(requestType==RequestType.Cache_Write)
				{
					cachewritemiss=true;
				}
				if(requestType==RequestType.Cache_Read)
				{
					cachereadmiss=true;
				}
				//missed in all partitions; to search in the lower level
				if (this.mycoherence != null) 
				{
					if (requestType == RequestType.Cache_Write) {
						mycoherence.writeMiss(addr, this);
					} else if (requestType == RequestType.Cache_Read) {
						mycoherence.readMiss(addr, this);
					}
				} 
				else 
				{
					//if(this.isL1cache() && numPartitions == 2 && requestType == RequestType.Cache_Write && containingMemSys.core.getCoreConfig().APMTrain == true)
					if(this.isL1cache() && requestType == RequestType.Cache_Write)	
						sendRequestToNextLevel(addr, RequestType.Cache_Write, event.PC);
					else
						sendRequestToNextLevel(addr, RequestType.Cache_Read, event.PC);
				}
				
				//if(!(this.isL1cache() && numPartitions == 2 && requestType == RequestType.Cache_Write && containingMemSys.core.getCoreConfig().APMTrain == true))
				if(!(this.isL1cache() && requestType == RequestType.Cache_Write))	
					mshr.addToMSHR(event);
				
				//if(this.myprefetcher != null && !(this.isL1cache() && numPartitions > 1))
				if(this.myprefetcher != null 
					&& (!(numPartitions > 1) //not a hybrid cache
					&& (this.isL1cache()  && requestType == RequestType.Cache_Read //read miss at L1
						|| !this.isL1cache() )))//miss at L2 or Lower
				{
					this.myprefetcher.handleMissAtAddress(addr, event.PC);
				}
			}
		}
	}

	public HashMap<Long,Boolean> blockAddressesPrefetched;

	protected void cacheHit1(long addr, RequestType requestType, CacheLine cl,
			AddressCarryingEvent event, int foundIn) {
		
		int curPartition = event.partitionIndex;
		
		if(blockAddressesPrefetched.containsKey(getLineAddress(addr)))
		{
			myprefetcher.incrementNumberOfUsefulPrefetches();
			while(blockAddressesPrefetched.containsKey(getLineAddress(addr)))
				blockAddressesPrefetched.remove(getLineAddress(addr));
		}
		
		if (requestType == RequestType.Cache_Read) {
			if(this.isL1cache()&& this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
			{
				updateOnReadHit(addr);
			}
			if(this.isL1cache()&& this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
			{
				updateOnWriteHit(addr);//TODO check
			}
			sendAcknowledgement1(event, foundIn);
		} else if (requestType == RequestType.Cache_Write) {
			if(event.getRequestingElement() != this
					&& ((writeLatency[curPartition] - readLatency[curPartition]) > 0))
			{
					//this case refers to when the line to be written to is found in the cache
					//time for line searching has already been spent
					//now spend time for writing
					event.update(this, this);
					scheduleEventForPartition(event);
					//to correct the double counting of stats
					noOfAccesses--;
					noOfRequests--;
					noOfWritesReceived--;
					hits[event.partitionIndex]--;
					
			}
			else
			{
				if(this.writePolicy == WritePolicy.WRITE_THROUGH) {
					sendRequestToNextLevel(addr, RequestType.Cache_Write, -1); //TODO PC not set properly assuming lower level caches will not be hybrid
				}
				
				if( cl != null && (cl.getState() == MESI.SHARED || cl.getState() == MESI.EXCLUSIVE)  && 
						(mycoherence!=null)) {
					handleCleanToModified(addr, event);
				}
			}
		} else {
			misc.Error.showErrorAndExit("cache hit unknown event type\n" + event + "\ncache : " + this);
		}
		
		//XXX (hybrid-cache) do we want to do any migrations?
		if(this.isL1cache() && numPartitions == 2 )
		{
			if(curPartition == 0
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true // if criticality aware, then the line is not critical
					&& containingMemSys.core.getCoreConfig().MigrateOnHitP0toP1
					&& isLineCritical(addr, cl.getPC()) == false
					&& // if write aware, then not write intensive
						(containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC) == false)
					&& // if dead block aware, then not a dead block
						(containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(event.PC) == false)
					&& incomingWriteBuffer[1].isFull() == false)
			{
				p0p1Migration++;
				sr_st_mig++;
				updateStateOfCacheLine(addr, MESI.INVALID);
				AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr);
				migrationEvent.partitionIndex = 1;
				migrationEvent.PC = cl.getPC();
				scheduleEventForPartition(migrationEvent);	
			}
		
			//APM case
			/*if(curPartition == 1 && (containingMemSys.core.getCoreConfig().APMWriteBurstAware == true // it write aware, then the line is write intensive
							&& requestType == RequestType.Cache_Write
							&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC))
		&& incomingWriteBuffer[0].isFull() == false)
			{
				p1p0Migration++;
				st_sr_mig++;
				updateStateOfCacheLine(addr, MESI.INVALID);
				AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr, foundIn);
				migrationEvent.partitionIndex = 0;
				migrationEvent.PC = cl.getPC();
				scheduleEventForPartition(migrationEvent);						
			}*/
			if(
				curPartition == 1 && incomingWriteBuffer[0].isFull() == false &&
				//hybrid cache
				(
					containingMemSys.core.getCoreConfig().APM2014 == false &&
					(
					(
						(
							containingMemSys.core.getCoreConfig().CriticalityAware == true // if criticality aware, then the line is critical
							&& containingMemSys.core.getCoreConfig().MigrateOnHitP1toP0
							&& isLineCritical(addr, cl.getPC()) == true
							/*&& (containingMemSys.core.getCoreConfig().APMWriteBurstAware == false // it write aware, then the line is write intensive
									|| (requestType == RequestType.Cache_Write
										&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC)))*/
						)
						||
						(
							containingMemSys.core.getCoreConfig().APMWriteBurstAware == true // it write aware, then the line is write intensive
							&& requestType == RequestType.Cache_Write
							&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC)
						)
					)
					&&
					// if dead block aware, then not a dead block
					(
						containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(event.PC) == false
					)
					)
				)
				||
				//APM case
				(					
					containingMemSys.core.getCoreConfig().APM2014 == true
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true // it write aware, then the line is write intensive
					&& requestType == RequestType.Cache_Write
					&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC)
				)
			)
			{
				p1p0Migration++;
				st_sr_mig++;
				updateStateOfCacheLine(addr, MESI.INVALID);
				AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr, foundIn);
				migrationEvent.partitionIndex = 0;
				migrationEvent.PC = cl.getPC();
				scheduleEventForPartition(migrationEvent);						
			}
		}
	}
	private void updateOnWriteHit(long addr) {
		CharacterisationTable.resetDeadBit(getLineAddress(addr));
		CharacterisationTable.checkandIncrementReadSatCount(getLineAddress(addr));
		CharacterisationTable.incrementnumWriteCount(getLineAddress(addr));
		for (int idx = 0; idx < assoc[0]; idx++)
		{
			int index = getNextIdx(getStartIdx(addr,0), idx, 0);
			CacheLine ll = this.lines[0][index];
			//System.out.println(ll.getAddress()+"   "+ getLineAddress(ll.getAddress()));
			//System.out.println("Cache Write hit ");
			CharacterisationTable.incrementnumAccessesCount(getLineAddress(ll.getAddress()));
		}

	}
	private void updateOnReadHit(long addr) {
		CharacterisationTable.resetDeadBit(getLineAddress(addr));
		CharacterisationTable.incrementReadCount(getLineAddress(addr));
		for (int idx = 0; idx < assoc[0]; idx++)
		{
			int index = getNextIdx(getStartIdx(addr,0), idx, 0);
			CacheLine ll = this.lines[0][index];
			//System.out.println(ll.getAddress()+"   "+ getLineAddress(ll.getAddress()));
			//System.out.println("Cache Read hit ");
			CharacterisationTable.incrementnumAccessesCount(getLineAddress(ll.getAddress()));
		}
	}
	protected void cacheHit(long addr, RequestType requestType, CacheLine cl,
			AddressCarryingEvent event) {
		
		int curPartition = event.partitionIndex;
		
		if (requestType == RequestType.Cache_Read) {
			sendAcknowledgement(event);
		} else if (requestType == RequestType.Cache_Write) {
			if(event.getRequestingElement() != this
					&& ((writeLatency[curPartition] - readLatency[curPartition]) > 0))
			{
					//this case refers to when the line to be written to is found in the cache
					//time for line searching has already been spent
					//now spend time for writing
					event.update(this, this);
					scheduleEventForPartition(event);
					//to correct the double counting of stats
					noOfAccesses--;
					noOfRequests--;
					noOfWritesReceived--;
					hits[event.partitionIndex]--;
					
			}
			else
			{
				if(this.writePolicy == WritePolicy.WRITE_THROUGH) {
					sendRequestToNextLevel(addr, RequestType.Cache_Write, -1); //TODO PC not set properly assuming lower level caches will not be hybrid
				}
				
				if(cl != null &&  (cl.getState() == MESI.SHARED || cl.getState() == MESI.EXCLUSIVE)  && 
						(mycoherence!=null)) {
					handleCleanToModified(addr, event);
				}
			}
		} else {
			misc.Error.showErrorAndExit("cache hit unknown event type\n" + event + "\ncache : " + this);
		}
		
		//XXX (hybrid-cache) do we want to do any migrations?
		if(this.isL1cache() && numPartitions == 2 )
		{
			if(curPartition == 0
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true // if criticality aware, then the line is not critical
					&& containingMemSys.core.getCoreConfig().MigrateOnHitP0toP1
					&& isLineCritical(addr, cl.getPC()) == false
					&& // if write aware, then not write intensive
						(containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC) == false)
					&& // if dead block aware, then not a dead block
						(containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(event.PC) == false)
					&& incomingWriteBuffer[1].isFull() == false)
			{
				p0p1Migration++;
				sr_st_mig++;
				updateStateOfCacheLine(addr, MESI.INVALID);
				AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr);
				migrationEvent.partitionIndex = 1;
				migrationEvent.PC = cl.getPC();
				scheduleEventForPartition(migrationEvent);	
			}
		
			if(curPartition == 1
					&& ((containingMemSys.core.getCoreConfig().CriticalityAware == true // if criticality aware, then the line is critical
					&& containingMemSys.core.getCoreConfig().MigrateOnHitP1toP0
					&& isLineCritical(addr, cl.getPC()) == true
					&& (containingMemSys.core.getCoreConfig().APMWriteBurstAware == false // it write aware, then the line is write intensive
							|| (requestType == RequestType.Cache_Write
								&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC))))
						|| // not criticality aware
							(containingMemSys.core.getCoreConfig().APMWriteBurstAware == true // it write aware, then the line is write intensive
							&& requestType == RequestType.Cache_Write
							&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(event.PC)))
					&& // if dead block aware, then not a dead block
						(containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(event.PC) == false)
					&& incomingWriteBuffer[0].isFull() == false)
			{
				p1p0Migration++;
				st_sr_mig++;
				updateStateOfCacheLine(addr, MESI.INVALID);
				AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr, foundIn);
				migrationEvent.partitionIndex = 0;
				migrationEvent.PC = cl.getPC();
				scheduleEventForPartition(migrationEvent);						
			}
		}
	}
	
	protected int whichPartitionToPlaceLine(long address, long PC)
	{
		//XXX (hybrid-cache)
		if (this.isL1cache() && numPartitions == 2)
		{
			//pure APM
			if(containingMemSys.core.getCoreConfig().APM2014 == true)
			{
				if(blockAddressesPrefetched.containsKey(getLineAddress(address)))
					return 0;
				else if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
					return -1;
				else 
					return 1;
			}

			if(containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == true
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true
					&& containingMemSys.core.getCoreConfig().CriticalityAware == false)
			{
				
				if(blockAddressesPrefetched.containsKey(getLineAddress(address)))
					return 0;
				else if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
					return -1; // -1 indicates no-allocate : the cache line is not placed in any of the partitions
				else if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC))
					return 0;
				else
					return 1;
			}
			else if(containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == true
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
					&& containingMemSys.core.getCoreConfig().CriticalityAware == false)
			{
				//dead block aware
				if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
					return -1; // -1 indicates no-allocate : the cache line is not placed in any of the partitions
				else
					return 1;
			}
			else if(containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == false
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true
					&& containingMemSys.core.getCoreConfig().CriticalityAware == false)
			{
				//write burst aware
				if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC))
					return 0;
				else
					return 1;
			}
			else if(containingMemSys.core.getCoreConfig().APMTrain == false
					&& containingMemSys.core.getCoreConfig().APMDeadAware == false
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true)
			{
				//criticality aware
				if(isLineCritical(address, PC))
					return 0;
				else
					return 1;
			}
			else if(containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == true
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true)
			{
				//criticality and dead block aware
				if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
					return -1; // -1 indicates no-allocate : the cache line is not placed in any of the partitions
				if(isLineCritical(address, PC))
					return 0;
				else
					return 1;
			}
			else if(containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == false
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true)
			{
//				//criticality and write burst aware
//				if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC)
//						&& isLineCritical(address, PC) == false)
//					return -1; // not critical and write intensive
//				if(isLineCritical(address, PC))
//					return 0; // critical
//				else
//					return 1; // not critical and not write intensive
				if(isLineCritical(address, PC))
					return 0; // critical
				if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC))
					return 0; // write intensive
				else
					return 1; // not critical and not write intensive
			}
			else if(containingMemSys.core.getCoreConfig().APM2014 == false
					&&containingMemSys.core.getCoreConfig().APMTrain == true
					&& containingMemSys.core.getCoreConfig().APMDeadAware == true
					&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true
					&& containingMemSys.core.getCoreConfig().CriticalityAware == true)
			{
				//criticality, dead block, and write burst aware
//				if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
//					return -1; // dead
//				if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC)
//						&& isLineCritical(address, PC) == false)
//					return -1; // not critical and write intensive
//				if(isLineCritical(address, PC))
//					return 0; // critical
//				else
//					return 1; // not critical and not write intensive
				if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByPC(PC))
					return -1; // dead
				if(isLineCritical(address, PC))
					return 0; // critical
				if(((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByPC(PC))
					return -1; // write intensive*/
				else
					return 1; // not critical and not write intensive
			}
			else
				return 0;
		}
		else
		{
			return 0;
		}
	}
	
	boolean isLineCritical(long address, long PC)
	{
		if(ArchitecturalComponent.getCore(0).getCoreConfig().predictorTableIndex == "LineAddress")
			return (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(address)) != 0);
		else
			return (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.PCPredictorTable.predict(PC) != 0);
	}

	protected void handleMemResponse(AddressCarryingEvent memResponseEvent) {
		
		long addr = memResponseEvent.getAddress();
		int foundIn = memResponseEvent.getFoundIn();
		
		//System.out.println("respnse from mm" + "\t"+ String.format("0x%016X",addr));
		if(foundIn == 0 ) {
		//	System.out.println("respnse from mm" + "\t"+ String.format("0x%016X",addr));
			foundIn = 5;
		}
		if(this.isL1cache()&& this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
		{
			addEntriesOnMissesDemandAndPrefetch(addr);
		}

		processReadEventsInMSHR(addr,foundIn); //while the content is being written to the right partition, waiting read requests may be serviced
		/*if(getLineAddress(140724890864448l)==getLineAddress(addr))
		{
			System.out.println("............");
		}*/
		int partitionToPlaceLineIn;
		if(memResponseEvent.partitionIndex == 0)
		{
			//if(this.isL1cache() && numPartitions == 2 && containingMemSys.core.getCoreConfig().APMTrain == true)
			{
				partitionToPlaceLineIn = whichPartitionToPlaceLine(addr, memResponseEvent.PC);
			}
//			else
//			{
//				partitionToPlaceLineIn = whichPartitionToPlaceLine(addr, -1);
//			}
			if(partitionToPlaceLineIn > 0)
			{
				// (hybrid-cache) only write latency of first partition has been spent; to spend write latency of current partition
				if(incomingWriteBuffer[1].isFull() == false)
				{
					memResponseEvent.update(0);
					memResponseEvent.partitionIndex = partitionToPlaceLineIn;
					scheduleEventForPartition(memResponseEvent);
				}
				else
				{
					memResponseEvent.setEventTime(GlobalClock.getCurrentTime()+24);
					this.getEventQueue().addEvent(memResponseEvent);                                        
				}
				return;
			}
		}
		else
		{
			partitionToPlaceLineIn = memResponseEvent.partitionIndex;
		}
		
		if(partitionToPlaceLineIn != -1)
		{
			if(isThereAnUnlockedOrInvalidEntryInCacheSet(addr)) {
				noOfResponsesReceived++;
				if(cachewritemiss || cachereadmiss) {
					toplaceline=true;
				}
				if (this.isL1cache() && memResponseEvent.partitionIndex ==0 )
				{
					l2p0NewLine++;
					sramplaced++;
				}
				if (this.isL1cache() && memResponseEvent.partitionIndex ==1 )
				{
					l2p1NewLine++;
					sttramplaced++;
				}
				if (this.isL2cache() && memResponseEvent.partitionIndex ==0 )
			 {
				 l3l2NewLine++;
			 }
				if(this.isL1cache() && this.numPartitions == 2)
				{// make sure that the line is in no other partition 
					CacheLine cl = this.access(addr, (1 - partitionToPlaceLineIn));
					if(cl != null)
						cl.setState(MESI.INVALID);
				}
				this.fillAndSatisfyRequests(addr, partitionToPlaceLineIn,foundIn, memResponseEvent.PC);
			} else {
				memResponseEvent.setEventTime(GlobalClock.getCurrentTime()+24);
				this.getEventQueue().addEvent(memResponseEvent);
			}
		}
		else
		{
			processWriteEventsInMSHR(addr);
			processEventsInPendingList();
		}
	}

	private void addEntriesOnMissesDemandAndPrefetch(long addr) {
		DataRow row = new DataRow(getLineAddress(addr), true, 1, 1, 0, 1, 0, 0);
		this.CharacterisationTable.addRow(row);
		for (int idx = 0; idx < assoc[0]; idx++)
		{
			int index = getNextIdx(getStartIdx(addr,0), idx, 0);
			CacheLine ll = this.lines[0][index];
			//System.out.println(ll.getAddress()+"   "+ getLineAddress(ll.getAddress()));
			//System.out.println("Add numaccesses for other rows when Miss");
			CharacterisationTable.incrementnumAccessesCount(getLineAddress(ll.getAddress()));
		}

	}
	public void sendRequestToNextLevel(long addr, RequestType requestType, long PCThatRequestedLine) {
		Cache c = this.nextLevel;
		AddressCarryingEvent event = null;
		if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
		{
		String msg = "@s.request"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"cache.level.request.sent-"+ c + "\n";
		ReorderBuffer.writelog(msg);
		}
		if (c != null) {
			if(c.AMAT != -1 && requestType == RequestType.Cache_Read)
			{
				event = new AddressCarryingEvent(c.getEventQueue(), c.AMAT*c.stepSize, c, this,
						RequestType.Mem_Response, addr);
				this.getPort().put(event);
			}
			else
			{
				if(c.nucaType != NucaType.NONE)
				{
	//				 String nextLevelName = null;
	//                 if(nextLevel.cacheName.contains("["))
	//                 {
	//                         nextLevelName = nextLevel.cacheName.substring(0, nextLevel.cacheName.indexOf('['));
	//                 }
	//                 else
	//                 {
	//                         nextLevelName = nextLevel.cacheName;
	//                 }
	//
	//				NucaCache nuca = ArchitecturalComponent.nucaList.get(nextLevelName);
					c = ((NucaCache)c).getBank(((NocInterface)this.getComInterface()).getId(),addr);
				}
				event = new AddressCarryingEvent(c.getEventQueue(), 0, this, c,
						requestType, addr);
				event.PC= PCThatRequestedLine;
				addEventAtLowerCache(event, c);
				if(requestType == RequestType.Cache_Write)
				{
					c.incrementNumberOfOutstandingWrites();
				}
			}
		} else {
			Core core0 = ArchitecturalComponent.getCores()[0];
			//added later by kush
			MainMemoryDRAMController memController;
			if(SystemConfig.memControllerToUse==true){
				int chan=findChannelNumber(addr);
				memController = getComInterface()
						.getNearestMemoryController(chan);
			}
			else{
				memController = getComInterface()
						.getNearestMemoryController(0);	
			}

			event = new AddressCarryingEvent(core0.getEventQueue(), 0, this,
					memController, requestType, addr);
			event.PC= PCThatRequestedLine;
			sendEvent(event);
		}		
	}

	//added by kush
	public static int findChannelNumber(long physicalAddress){
		long tempA,tempB;
		int channelBits = log2(SystemConfig.mainMemoryConfig.numChans);
		
		int DataBusBytesOffest = log2(SystemConfig.mainMemoryConfig.DATA_BUS_BYTES);		//for 64 bit bus -> 8 bytes -> lower 3 bits of address irrelevant
		
		int ColBytesOffset = log2(SystemConfig.mainMemoryConfig.BL);		
		//these are the bits we need to throw away because of "bursts". The column address is incremented internally on bursts
		//So for a burst length of 4, 8 bytes of data are transferred on each burst
		//Each consecutive 8 byte chunk comes for the "next" column
		//So we traverse 4 columns in 1 request. Thus the lower log2(4) bits become irrelevant for us. Throw them away
		//Finally we get 8 bytes * 4 = 32 bytes of data for a 64 bit data bus and BL = 4.
		//This is equal to a cache line
		
		//For clarity
		//Throw away bits to account for data bus size in bytes
		//and for burst length
		physicalAddress >>>= (DataBusBytesOffest + ColBytesOffset); 		//using >>> for unsigned right shift
		//System.out.println("Shifted address by " + (DataBusBytesOffest + ColBytesOffset) + " bits");
				
				
		//By the same logic, need to remove the burst-related column bits from the column bit width to be decoded
		//colEffectiveBits = colBits - ColBytesOffset;
	
		//row:rank:bank:col:chan
		
		tempA = physicalAddress;
		physicalAddress = physicalAddress >>> channelBits;			//always unsigned shifting
		tempB = physicalAddress << channelBits;
		//System.out.println("Shifted address by " + rankBits + " bits");
		int decodedChan = (int) (tempA ^ tempB);
		return decodedChan;
	}
	
	public static int log2(int a)
	{
		return (int) (Math.log(a)/Math.log(2));
	}
	
	private boolean isTopLevelCache() {
		return this.cacheConfig.firstLevel;
	}

	public boolean isL2cache() {
		// I am not a first level cache.
		// But a cache connected on top of me is a first level cache
		return (this.cacheConfig.firstLevel == false && this.prevLevel.get(0).cacheConfig.firstLevel == true);
	}

	public boolean isIcache() {
		return (this.cacheConfig.firstLevel == true && (this.cacheConfig.cacheDataType == CacheDataType.Instruction || this.cacheConfig.cacheDataType == CacheDataType.Unified));
	}

	public boolean isL1cache() {
		return (this.cacheConfig.firstLevel == true && (this.cacheConfig.cacheDataType == CacheDataType.Data || this.cacheConfig.cacheDataType == CacheDataType.Unified));
	}

	private boolean isSharedCache = false;

	public boolean isSharedCache() {
		return isSharedCache;
	}

	public boolean isPrivateCache() {
		return !isSharedCache();
	}

	public boolean addEventAtLowerCache(AddressCarryingEvent event, Cache c) {
		if (c.isBusy(event.getAddress()) == false) {
			sendEvent(event);
			c.workingSetUpdate();
			return true;
		} else {
			// Slight approximation used. MSHR full is a rare event.
			// On occurrence of such events, we just add this event to the pending events list of the lower level cache.
			// The network congestion and the port occupancy of the next level is not modelled in such cases.
			// It must be noted that the MSHR full event of the first level caches is being modelled correctly.
			// This approximation applies only to non-firstlevel caches.
			c.eventsWaitingOnMSHR.add(event);
//			System.out.println();
			return false;
		}
	}

	LineBuffer incomingWriteBuffer[];
	public int deadCount;
	public int notDeadCount;
	public int numLineswithNoLoadAccesses;
	public int DeadCriticalWICount;
	public int NotDeadCriticalWICount;
	public int NotDeadNotCriticalWICount;
	public int NotDeadNotCriticalNotWICount;
	public int NotDeadCriticalNotWICount;
	public int DeadCriticalNotWICount;
	public int DeadNotCriticalNotWICount;
	public int DeadNotCriticalWICount;
	public int NotCategorised;
	public void fillAndSatisfyRequests(long addr, int partitionIndex, int fin, long PCThatRequestedLine) {
		
		if(this.isL1cache() && numPartitions == 2 && containingMemSys.core.getCoreConfig().APMTrain == true && blockAddressesPrefetched.containsKey(getLineAddress(addr)))
		{
			((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.prefetchWrite(getLineAddress(addr));
		}
		CacheLine evictedLine = this.fill(addr, MESI.SHARED, partitionIndex, PCThatRequestedLine);
		if(
			(this.isL1cache() && evictedLine!=null && partitionIndex==0 && numPartitions==2 && incomingWriteBuffer[1].isFull() == false)
			&&
			(
				(
					containingMemSys.core.getCoreConfig().APM2014 == false &&
//						(containingMemSys.core.getCoreConfig().CriticalityAware == true
//						|| containingMemSys.core.getCoreConfig().APMDeadAware == true)
//					&&
					(
					
						(
							containingMemSys.core.getCoreConfig().CriticalityAware == true
							&& ArchitecturalComponent.getCore(0).getCoreConfig().MigrateOnEvictionP0toP1
							&&
							(
								containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
								|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByAddress(addr) == false
							)
						)
						||
						(
							containingMemSys.core.getCoreConfig().CriticalityAware == false
							&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == true /*|| containingMemSys.core.getCoreConfig().CriticalityAware == false*/ /* APM does migrate write intensive lines from SRAM to STTRAM */
							&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isWriteBurstByAddress(addr) == false
						)
						||
						(
							containingMemSys.core.getCoreConfig().CriticalityAware == false
							//&& containingMemSys.core.getCoreConfig().APMWriteBurstAware == false
						)
					
					&& // not dead block aware, or not a dead block
					(
						containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByAddress(addr) == false
					)
				)
				)
				||
				(
					containingMemSys.core.getCoreConfig().APM2014 == true 
					&&
					(
						containingMemSys.core.getCoreConfig().APMDeadAware == false
						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByAddress(addr) == false
					)
				)
			)
		)
// if(this.isL1cache() && evictedLine!=null && partitionIndex==0 && numPartitions==2 &&
// (containingMemSys.core.getCoreConfig().APMDeadAware == false
// 						|| ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.APMsubsystem.isLineDeadByAddress(addr) == false)
// 				&& incomingWriteBuffer[1].isFull() == false)
		{
			p0p1Eviction++;
			//System.out.println("evicted line"+evictedLine);
			long evictedlineaddr = evictedLine.getAddress();
			//System.out.println("evicted line addr"+evictedlineaddr );
			//String msg = String.format("0x%016X",addr) + getLineAddress(evictedlineaddr) + "\t" + "Evicted line from P0 sent to P1 at Time :" + GlobalClock.getCurrentTime()+ "\n";
			//ReorderBuffer.writelog(msg);
			updateStateOfCacheLine(evictedlineaddr, MESI.INVALID);
			AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, evictedlineaddr, fin);
			migrationEvent.partitionIndex = 1;
			migrationEvent.PC = evictedLine.getPC();
			scheduleEventForPartition(migrationEvent);
		}
		else
			{
			handleEvictedLine(evictedLine);
			}
		processEventsInMSHR1(addr, fin);		
	}
	
	protected void processEventsInMSHR1(long addr, int fin) {
		LinkedList<AddressCarryingEvent> missList = mshr.removeEventsFromMSHR(addr);
		AddressCarryingEvent writeEvent = null;
				
		for(AddressCarryingEvent event : missList) {
			
			switch(event.getRequestType()) {
				case Cache_Read: {
					sendAcknowledgement1(event,fin);
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process read miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}
					break;
				}
				
				case Cache_Write: {
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process write miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}
					CacheLine cl = null;
					for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
					{
						cl = accessValid(addr, partitionIndex);
						if(cl != null)
							break; //assuming a cache line can reside in maximum one partition 
					}
					
					if(cl!=null) {
						updateStateOfCacheLine(addr, MESI.MODIFIED);
						writeEvent = event;
					} else {
						misc.Error.showErrorAndExit("Cache write expects a line here : " + event);
					}
					
					break;
				}
				
				case DirectoryEvictedFromCoherentCache:
				case EvictCacheLine: {
					updateStateOfCacheLine(addr, MESI.INVALID);
					addUnprocessedEventsToEventQueue(missList);
					
					processEventsInPendingList();
					return;
				}
			}
		}
		
		if(writeEvent!=null && writePolicy==WritePolicy.WRITE_THROUGH) {
			sendRequestToNextLevel(addr, RequestType.Cache_Write, -1); //TODO PC not set properly assuming lower level caches will not be hybrid
		}
		
		processEventsInPendingList();
	}
	protected void processEventsInMSHR(long addr) {
		LinkedList<AddressCarryingEvent> missList = mshr.removeEventsFromMSHR(addr);
		AddressCarryingEvent writeEvent = null;
				
		for(AddressCarryingEvent event : missList) {
			
			switch(event.getRequestType()) {
				case Cache_Read: {
					
					sendAcknowledgement(event);
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process read miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}
					break;
				}
				
				case Cache_Write: {
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process write miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}
					CacheLine cl = null;
					for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
					{
						cl = accessValid(addr, partitionIndex);
						if(cl != null)
							break; //assuming a cache line can reside in maximum one partition 
					}
					
					if(cl!=null) {
						updateStateOfCacheLine(addr, MESI.MODIFIED);
						writeEvent = event;
					} else {
						misc.Error.showErrorAndExit("Cache write expects a line here : " + event);
					}
					
					break;
				}
				
				case DirectoryEvictedFromCoherentCache:
				case EvictCacheLine: {
					updateStateOfCacheLine(addr, MESI.INVALID);
					addUnprocessedEventsToEventQueue(missList);
					
					processEventsInPendingList();
					return;
				}
			}
		}
		
		if(writeEvent!=null && writePolicy==WritePolicy.WRITE_THROUGH) {
			sendRequestToNextLevel(addr, RequestType.Cache_Write, -1); //TODO PC not set properly assuming lower level caches will not be hybrid
		}
		
		processEventsInPendingList();
	}
	protected void processReadEventsInMSHR(long addr, int foundIn) {
		LinkedList<AddressCarryingEvent> missList = mshr.removeEventsFromMSHR(addr);
				
		for(AddressCarryingEvent event : missList) {
			
			switch(event.getRequestType()) {
				case Cache_Read: {
					if(this.isL1cache()&& this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
					{
						criticalityCharacterisationUpdates(event, addr);
					}
					sendAcknowledgement1(event, foundIn);
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process read miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}

					break;
				}
				
				case Cache_Write: {
					mshr.addToMSHR(event);
					break;
				}
			}
		}
	}
	private void criticalityCharacterisationUpdates(AddressCarryingEvent event, long addr) {
		long targetSerialNumber = event.sNum;
		CharacterisationTable.incrementLoadAccessCount(getLineAddress(addr));
		boolean lineFoundinSlackFile = false;
		for(int i=0;i<numLinesInSlackTableb;i++)
		{
			if (instructionSerialNumber[i] == targetSerialNumber) 
			{
				if(globalSlack[i]<ArchitecturalComponent.getCore(0).getCoreConfig().gslack)
				{
					//System.out.println(getLineAddress(addr));
					CharacterisationTable.incrementCriticalCount(getLineAddress(addr));
				}
				lineFoundinSlackFile=true;
				break; // Stop searching after finding the first match
			}
		}
		if(!lineFoundinSlackFile)
			System.out.println(targetSerialNumber);
	}
	protected void processWriteEventsInMSHR(long addr) {
		LinkedList<AddressCarryingEvent> missList = mshr.removeEventsFromMSHR(addr);
		
		for(AddressCarryingEvent event : missList) {
			
			switch(event.getRequestType()) {
				case Cache_Write: {
					sendRequestToNextLevel(event.getAddress(), RequestType.Cache_Write, -1); //TODO PC not set properly assuming lower level caches are not hybrid
					return;
				}
			}
		}
	}

	private void processEventsInPendingList() {
		int size = eventsWaitingOnMSHR.size();
		for(int i = 0; i < size; i++)
		{
			if(eventsWaitingOnMSHR.isEmpty())
			{
				break;
			}
			
			AddressCarryingEvent event = eventsWaitingOnMSHR.get(i);
			if(mshr.isMSHRFull(event.getAddress()))
			{
				continue;
			}

			event.getProcessingElement().handleEvent(event.getEventQ(), event);
			
			eventsWaitingOnMSHR.remove(event);
			i--;
			size--;
		}
	}

	protected void handleEvictedLine(CacheLine evictedLine) {
		if (evictedLine != null && evictedLine.getState() != MESI.INVALID) {
			if(this.isL1cache()&& this.containingMemSys.core.getCoreConfig().CharacteriseDeadWriteIntensiveRPWCritical)
			{
				CharacteriseEvictedLine(evictedLine.getAddress());
			}
			if(mshr.isAddrInMSHR(evictedLine.getAddress())) {
				misc.Error.showErrorAndExit("evicting locked line : " + evictedLine + ". cache : " + this);
			}
			if (mycoherence != null) {
				 AddressCarryingEvent evictEvent = mycoherence.evictedFromCoherentCache(evictedLine.getAddress(), this);
				 mshr.addToMSHR(evictEvent);
			} else if (evictedLine.isModified() && writePolicy == WritePolicy.WRITE_BACK) {
				sendRequestToNextLevel(evictedLine.getAddress(), RequestType.Cache_Write, evictedLine.getPC());
			}
			while(blockAddressesPrefetched.containsKey(getLineAddress(evictedLine.getAddress())))
				blockAddressesPrefetched.remove(getLineAddress(evictedLine.getAddress()));
		}
	}

	public void CharacteriseEvictedLine(long address) {
		totalNumLinesCharacterised++;
		boolean isDead=false;
		if(CharacterisationTable.getRowByAddress(getLineAddress(address)).isDead())
		{
			deadCount++;
			isDead = true;
		}
		else
		{
			notDeadCount++;
		}
		float writeratio = (float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getNumWrite()/ (float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getNumAccesses();
		for (int i = 0; i < binCountWriteIntensive.length; i++)
		{
			if(writeratio <= (float)i/(float)(binCountWriteIntensive.length-1))
			{
				binCountWriteIntensive[i]++;
				break;
			}
		}
		float readsperwriteratio = (float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getloadAccessCount()/(float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getNumWrite();
		for (int i = 0; i < binCountReadsperWrite.length; i++)
		{
			if(readsperwriteratio<=i)
			{
				binCountReadsperWrite[i]++;
				break;
			}
		}
		boolean isWriteIntensive=false;
		if (writeratio>0.09||readsperwriteratio==0)
			isWriteIntensive=true;
		float criticalRatio = (float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getcriticalCount()/(float)CharacterisationTable.getRowByAddress(getLineAddress(address)).getloadAccessCount();
		boolean criticalityCounted=false;
		for (int i = 0; i < binCountCriticality.length; i++)
		{
			if(criticalRatio<=(float)i/(float)(binCountCriticality.length-1))
			{
				binCountCriticality[i]++;
				criticalityCounted=true;
				break;
			}
		}
		if(!criticalityCounted)
			numLineswithNoLoadAccesses++;
		boolean isCritical=false;
		if(criticalRatio>0.125) // inspired by fields model
			isCritical = true;
		if((isDead)&&(isCritical)&&(isWriteIntensive))
			DeadCriticalWICount++;
		else if((!isDead)&&(isCritical)&&(isWriteIntensive))
			NotDeadCriticalWICount++;
		else if((!isDead)&&(!isCritical)&&(isWriteIntensive))
			NotDeadNotCriticalWICount++;
		else if((!isDead)&&(!isCritical)&&(!isWriteIntensive))
			NotDeadNotCriticalNotWICount++;
		else if((!isDead)&&(isCritical)&&(!isWriteIntensive))
			NotDeadCriticalNotWICount++;
		else if((isDead)&&(isCritical)&&(!isWriteIntensive))
			DeadCriticalNotWICount++;
		else if((isDead)&&(!isCritical)&&(!isWriteIntensive))
			DeadNotCriticalNotWICount++;
		else if((isDead)&&(!isCritical)&&(isWriteIntensive))
			DeadNotCriticalWICount++;
		else
			NotCategorised++;
		CharacterisationTable.deleteRowByAddress(getLineAddress(address));
	}
	private void handleCleanToModified(long addr, AddressCarryingEvent event) {
		if(mycoherence!=null) {
			mycoherence.writeHit(addr, this);
			mshr.addToMSHR(event);
		} else {
			sendRequestToNextLevel(addr, RequestType.Cache_Write, -1); //TODO PC not set properly assuming hybrid cache will not be a coherent one
		}		
	}

	private void addUnprocessedEventsToEventQueue(LinkedList<AddressCarryingEvent> missList) {
		int timeToSet = missList.size() * -1;
		boolean startAddition = false;
		for(AddressCarryingEvent event : missList) {
			if(startAddition == true) {
				event.setEventTime(timeToSet);
				getEventQueue().addEvent(event);
				timeToSet++;
			}
			if(event.getRequestType()==RequestType.EvictCacheLine
					|| event.getRequestType()==RequestType.DirectoryEvictedFromCoherentCache) {
				startAddition = true;
			}
		}		
	}
	public void sendAcknowledgement1(AddressCarryingEvent event,int foundIn) {
		RequestType returnType = null;
		if(event.getRequestType()==RequestType.Cache_Read) {
			returnType = RequestType.Mem_Response;
		} else {
			misc.Error.showErrorAndExit("sendAcknowledgement is meant for cache read operation only : " + event);
		}
		
		AddressCarryingEvent memResponseEvent = new AddressCarryingEvent(
				event.getEventQ(), 0, event.getProcessingElement(),
				event.getRequestingElement(), returnType,
				event.getAddress(), foundIn);
		memResponseEvent.PC = event.PC;
		
		sendEvent(memResponseEvent);
		noOfResponsesSent++;

		// if(ArchitecturalComponent.getCores()[1].getNoOfInstructionsExecuted()
		// > 6000000l)
		// System.out.println("sending mem response from " +
		// event.getProcessingElement() + " to " + event.getRequestingElement()
		// + " for addr : " + event.getAddress());
	}
	public void sendAcknowledgement(AddressCarryingEvent event) {
		RequestType returnType = null;
		
		if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
		{
			String msg = "@s.Ack"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(event.getAddress()))+"\t"+"req.byte-"+String.format("0x%016X",event.getAddress())+"\t"+"req.type-"+event.getRequestType()+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"nil"+"\n";
			ReorderBuffer.writelog(msg);
		}
		if(event.getRequestType()==RequestType.Cache_Read) {
			returnType = RequestType.Mem_Response;
		} else {
			misc.Error.showErrorAndExit("sendAcknowledgement is meant for cache read operation only : " + event);
		}
		
		AddressCarryingEvent memResponseEvent = new AddressCarryingEvent(
				event.getEventQ(), 0, event.getProcessingElement(),
				event.getRequestingElement(), returnType,
				event.getAddress());
		
		sendEvent(memResponseEvent);
		noOfResponsesSent++;

		// if(ArchitecturalComponent.getCores()[1].getNoOfInstructionsExecuted()
		// > 6000000l)
		// System.out.println("sending mem response from " +
		// event.getProcessingElement() + " to " + event.getRequestingElement()
		// + " for addr : " + event.getAddress());
	}
	
	
	public long computeTag(long addr, int partitionIndex) {
		long tag = addr >>> (numSetsBits[partitionIndex] + blockSizeBits);
		return tag;
	}

	public int getSetIdx(long addr, int partitionIndex) {
		int startIdx = getStartIdx(addr, partitionIndex);
		return startIdx / assoc[partitionIndex];
	}

	public int getStartIdx(long addr, int partitionIndex) {
		long SetMask = (1 << (numSetsBits[partitionIndex])) - 1;
		int startIdx = (int) ((addr >>> blockSizeBits) & (SetMask));
		return startIdx;
	}

	public int getNextIdx(int startIdx, int idx, int partitionIndex) {
		int index = startIdx + (idx << numSetsBits[partitionIndex]);
		return index;
	}
	
	public CacheLine accessValidAcrossPartitions(long addr) {
		CacheLine cl = null;
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			cl = accessValid(addr, partitionIndex);
			if(cl != null)
				return cl;
		}
		return null;
	}

	public CacheLine accessValid(long addr, int partitionIndex) {
		CacheLine cl = access(addr, partitionIndex);
		if (cl != null && cl.getState() != MESI.INVALID) {
			return cl;
		} else {
			return null;
		}
	}

	public CacheLine access(long addr, int partitionIndex) {
		/* compute startIdx and the tag */
		int startIdx = getStartIdx(addr, partitionIndex);
		long tag = computeTag(addr, partitionIndex);

		/* search in a set */
		for (int idx = 0; idx < assoc[partitionIndex]; idx++) {
			// calculate the index
			int index = getNextIdx(startIdx, idx, partitionIndex);
			// fetch the cache line
			CacheLine ll = this.lines[partitionIndex][index];
			// If the tag is matching, we have a hit
			if (ll.hasTagMatch(tag)) {
				set_No = startIdx;
				return ll;
			}
		}
		return null;
	}

	protected void mark(CacheLine ll, long tag) {
		ll.setTag(tag);
		mark(ll);
	}

	private void mark(CacheLine ll) {
		ll.setTimestamp(timestamp);
		timestamp += 1.0;
	}

	private void makeCache(boolean isDirectory) {
		lines = new CacheLine[numPartitions][];
		for(int i = 0; i < numPartitions; i++)
		{
			lines[i] = new CacheLine[numLines[i]];
			for (int j = 0; j < numLines[i]; j++) {
				lines[i][j] = new CacheLine(isDirectory);
			}
		}
	}

	private int getNumLines(int partitionIndex) {
		long totSize = size[partitionIndex];
		return (int) (totSize / (long) (blockSize));
	}

	protected CacheLine accessAndMark(long addr, int partitionIndex) {
		CacheLine cl = accessValid(addr, partitionIndex);
		if (cl != null) {
			mark(cl);
		}
		return cl;
	}

	public CacheLine fill(long addr, MESI stateToSet, int partitionIndex, long PCThatRequestedLine) // Returns a copy of the
														// evicted line
	{
		//XXX (hybrid-cache) factor in criticality in the eviction policy
		CacheLine evictedLine = null;
		/* compute startIdx and the tag */
		int startIdx = getStartIdx(addr, partitionIndex);
		long tag = computeTag(addr, partitionIndex);
		boolean addressAlreadyPresent = false;
		/* find any invalid lines -- no eviction */
		CacheLine fillLine = null;
		boolean evicted = false;

		// ------- Check if address is in cache ---------
		for (int idx = 0; idx < assoc[partitionIndex]; idx++) {
			int nextIdx = getNextIdx(startIdx, idx, partitionIndex);
			CacheLine ll = this.lines[partitionIndex][nextIdx];
			if (ll.getTag() == tag) {
				addressAlreadyPresent = true;
				fillLine = ll;
				set_No = startIdx;
				cond1=true;
				//String msg = "@fill- addr found in cache"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"cache level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set no.-"+ set_No+ "\n";
				//ReorderBuffer.writelog(msg);
				break;
			}
		}
		
		if(fillLine == null)
		{
			// ------- Check if there's an invalid line ---------
			for (int idx = 0; !addressAlreadyPresent && idx < assoc[partitionIndex]; idx++) {
				int nextIdx = getNextIdx(startIdx, idx, partitionIndex);
				CacheLine ll = this.lines[partitionIndex][nextIdx];
				if (ll.isValid() == false && mshr.isAddrInMSHR(ll.getAddress())==false 
						|| (this.nucaType!= NucaType.NONE && ll.isValid() == false)) {
					fillLine = ll;
					set_No = startIdx;
					//String msg = "@fill- found invalid line"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"cache level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set no.-"+ set_No+ "\n";
					//ReorderBuffer.writelog(msg);
					cond2=true;
					break;
				}
			}
		}
		
		//CALRU
		if(fillLine == null)
		{
			if(evictionPolicy == EvictionPolicy.CALRU && this.containingMemSys.core.getCoreConfig().CriticalityAware == true)
			{
				double minTimeStamp = Double.MAX_VALUE;
				for (int idx = 0; !addressAlreadyPresent && idx < assoc[partitionIndex]; idx++) {
					int nextIdx = getNextIdx(startIdx, idx, partitionIndex);
					CacheLine ll = this.lines[partitionIndex][nextIdx];
					
					if (isLineCritical(ll.getAddress(), ll.getPC()) == false)
					{
						if(mshr.isAddrInMSHR(ll.getAddress())==true) {
							continue;
						}
						if (minTimeStamp > ll.getTimestamp()) {
							minTimeStamp = ll.getTimestamp();
							fillLine = ll;
							set_No = startIdx;
							//String msg = "@fill- found nc LRU line in P0"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"cache level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set no.-"+ set_No+ "\n";
							//ReorderBuffer.writelog(msg);
							evict_cond="found LRU non-critical line";
							cond3=true;
							evicted = true;
						}
					}
				}
			}
		}
		
		//LRU
		if(fillLine == null)
		{
			evicted = true;
			double minTimeStamp = Double.MAX_VALUE;
			for (int idx = 0; idx < assoc[partitionIndex]; idx++) {
				int index = getNextIdx(startIdx, idx, partitionIndex);
				CacheLine ll = this.lines[partitionIndex][index];

				if(mshr.isAddrInMSHR(ll.getAddress())==true) {
					continue;
				}

				if (minTimeStamp > ll.getTimestamp()) {
					minTimeStamp = ll.getTimestamp();
					fillLine = ll;
					set_No = startIdx;
					evict_cond="found unlocked valid line";
					cond4=true;
					//String msg = "@fill- found unlocked valid line"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"cache level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set no.-"+ set_No+ "\n";
					//ReorderBuffer.writelog(msg);
				}
			}
		}
		
		if (fillLine == null) {
			//System.out.println("event id="+e.serializationID);
			misc.Error.showErrorAndExit("Unholy mess !!");


		}
		
		/* if there has been an eviction */
		if (evicted) {
			evictedLine = (CacheLine) fillLine.clone();
			long evictedLinetag = evictedLine.getTag();
			evictedLinetag = (evictedLinetag << numSetsBits[partitionIndex])
					+ (startIdx / assoc[partitionIndex]);
			evictedLine.setTag(evictedLinetag);
			this.evictions[partitionIndex]++;
		}

		/* This is the new fill line */
		fillLine.setState(stateToSet);
		fillLine.setAddress(addr);
		mark(fillLine, tag);
//		if(this.isL1cache())
//			System.out.println();
		fillLine.setPC(PCThatRequestedLine);
		
		if(srammigrate)
		{
			reason="write in sram due to sttram migration";
			srammigrate=false;
		}
		if(sttrammigrate)
		{
			reason="write in sttram due to sram migration";
			sttrammigrate=false;
		}
		if(directorywritehit)
		{
			reason="write due to directory write hit";
			directorywritehit=false;
		}
		if(toplaceline)
		{
			reason="write due to placing line";
			toplaceline=false;
			cachereadmiss=false;
			cachewritemiss=false;
		}
		if(cond1)
		{
			cond="found cache add";
			cond1=false;
		}
		if(cond2)
		{
			cond="found invalid line ";
			cond2=false;
		}
		if(cond3)
		{
			cond="found LRU non-critical line";
			cond3=false;
		}
		if(cond4)
		{
			cond="found unlocked valid line";
			cond4=false;
		}
		if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
		{
		String msg = "@fill"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"cache.level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set.no.-"+ set_No+ "\t"+cond+"\t"+reason+"\t"+"evicted_line_addr-"+String.format("0x%016X",getLineAddress(evictedLine!=null ? evictedLine.getAddress() : 0))+"\n";
		ReorderBuffer.writelog(msg);
		}
		return evictedLine;
	}

	public LinkedList<AddressCarryingEvent> eventsWaitingOnMSHR = new LinkedList<AddressCarryingEvent>(); 

	public String toString() {
		return cacheName;
	}

	public EnergyConfig calculateAndPrintEnergy(FileWriter outputFileWriter,
			String componentName) throws IOException {
		EnergyConfig newPower = new EnergyConfig(energy.leakageEnergy,
				energy.readDynamicEnergy);
		EnergyConfig cachePower = new EnergyConfig(newPower, noOfAccesses);
		cachePower.printEnergyStats(outputFileWriter, componentName);
		return cachePower;
	}

	public void updateStateOfCacheLine(long addr, MESI newState) {
		
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			CacheLine cl = this.access(addr, partitionIndex);
			
			if (cl != null) {
	
				cl.setState(newState);
				
				if(newState==MESI.INVALID && mshr.isAddrInMSHR(addr)) {
					misc.Error.showErrorAndExit("Cannot invalidate a locked line. Addr : " + addr + ". Cache : " + this);
				}
	
				
				if (newState == MESI.INVALID) {
					if (isBelowCoherenceLevel()) {
						getPrevLevelCoherence().evictedFromSharedCache(addr, this);
					} else {
						for (Cache c : prevLevel) {
							sendAnEventFromMeToCache(addr, c, RequestType.EvictCacheLine);
						}
					}
					
					cl.setAddress(-1);
				} else {
					// If you are not below coherence, then keep the same state in the previous level caches
					// This ensures that the caches in the same core have the same MESI state
					if(isBelowCoherenceLevel()==false && this.isTopLevelCache()==false) {
						for(Cache c : prevLevel) {
							c.updateStateOfCacheLine(addr, newState);
						}
					}
				}
				
				break; //assuming a cache line can reside in maximum one partition
			}
		}
	}

	public EventQueue getEventQueue() {
		if (containingMemSys != null) {
			return containingMemSys.getCore().eventQueue;
		} else {
			return (ArchitecturalComponent.getCores()[0]).eventQueue;
		}
	}

	public Cache getNextLevelCache(long addr) {
		return nextLevel;
	}

	public void workingSetUpdate() {
		// Clear the working set data after every x instructions
		if (this.containingMemSys != null && this.workingSet != null) {

			if (isIcache()) {
				long numInsn = containingMemSys.getiCache().noOfRequests;
				long numWorkingSets = numInsn / workingSetChunkSize;
				if (numWorkingSets > containingMemSys.numInstructionSetChunksNoted) {
					this.clearWorkingSet();
					containingMemSys.numInstructionSetChunksNoted++;
				}
			} else if (isL1cache()) {
				long numInsn = containingMemSys.getiCache().noOfRequests;
				long numWorkingSets = numInsn / workingSetChunkSize;
				if (numWorkingSets > containingMemSys.numDataSetChunksNoted) {
					this.clearWorkingSet();
					containingMemSys.numDataSetChunksNoted++;
				}
			}
		}
	}

	TreeSet<Long> workingSet = null;
	long workingSetChunkSize = 0;
	public long numWorkingSetHits = 0;
	public long numWorkingSetMisses = 0;
	public long numFlushesInWorkingSet = 0;
	public long totalWorkingSetSize = 0;
	public long maxWorkingSetSize = Long.MIN_VALUE;
	public long minWorkingSetSize = Long.MAX_VALUE;

	void addToWorkingSet(long addr) {
		long lineAddr = addr >>> blockSizeBits;
		if (workingSet != null) {
			if (workingSet.contains(lineAddr) == true) {
				numWorkingSetHits++;
				return;
			} else {
				numWorkingSetMisses++;
				workingSet.add(lineAddr);
			}
		}
	}

	float getWorkingSetHitrate() {
		if (numWorkingSetHits == 0 && numWorkingSetMisses == 0) {
			return 0.0f;
		} else {
			return (float) numWorkingSetHits
					/ (float) (numWorkingSetHits + numWorkingSetMisses);
		}
	}

	void clearWorkingSet() {
		numFlushesInWorkingSet++;
		totalWorkingSetSize += workingSet.size();
		if (workingSet.size() > maxWorkingSetSize) {
			maxWorkingSetSize = workingSet.size();
		}

		if (workingSet.size() < minWorkingSetSize) {
			minWorkingSetSize = workingSet.size();
		}

		// System.out.println(this + " : For chunk " +
		// (numFlushesInWorkingSet-1) +
		// "\tworkSet = " + workingSet.size() +
		// "\tminSet = " + minWorkingSetSize +
		// "\tavgSet = " +
		// (float)totalWorkingSetSize/(float)numFlushesInWorkingSet +
		// "\tmaxSet = " + maxWorkingSetSize +
		// "\tworkSetHitrate = " + getWorkingSetHitrate());

		if (workingSet != null) {
			workingSet.clear();
		}
	}

	public long getLineAddress(long addr) {
		return addr >>> blockSizeBits;
	}

	protected AddressCarryingEvent sendAnEventFromMeToCache(long addr, Cache c,
			RequestType request) {
		// Create an event

		AddressCarryingEvent event = new AddressCarryingEvent(
				c.getEventQueue(), 0, this, c, request, addr);

		// 2. Send event to cache
		this.sendEvent(event);

		return event;
	}

	private Coherence getPrevLevelCoherence() {
		return prevLevel.get(0).mycoherence;
	}

	private boolean isBelowCoherenceLevel() {
		if (prevLevel != null && prevLevel.size() > 0
				&& prevLevel.get(0).mycoherence != null) {
			return true;
		} else {
			return false;
		}
	}

	protected boolean isThereAnUnlockedOrInvalidEntryInCacheSet(long addr) {
		
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			/* compute startIdx and the tag */
			int startIdx = getStartIdx(addr, partitionIndex);
	
			/* search in a set */
			for (int idx = 0; idx < assoc[partitionIndex]; idx++) {
				// calculate the index
				int index = getNextIdx(startIdx, idx, partitionIndex);
				// fetch the cache line
				CacheLine ll = lines[partitionIndex][index];
				// If the tag is matching, we have a hit
				
				if(ll.getAddress()==addr) {
					return true;
				}
				
				if ((ll.isValid() == false && mshr.isAddrInMSHR(ll.getAddress())==false 
						|| (this.nucaType!= NucaType.NONE && ll.isValid() == false))) {
					return true;
				}
				
				if(mshr.isAddrInMSHR(ll.getAddress())==false) {
					return true;
				}
	//			else if (ll.getState() == MESI.INVALID) {
	//				return true;
	//			} 
			}
		}
		
		return false;
	}
	
	public int numberOfLinesOfSetInMSHR(long addr)
	{
		int count = 0;
		for(int partitionIndex = 0; partitionIndex < numPartitions; partitionIndex++)
		{
			int startIdx = getStartIdx(addr, partitionIndex);
	
			for (int idx = 0; idx < assoc[partitionIndex]; idx++)
			{
				int index = getNextIdx(startIdx, idx, partitionIndex);
				CacheLine ll = lines[partitionIndex][index];
				if(mshr.isAddrInMSHR(ll.getAddress()))
				{
					count++;
				} 
			}
		}
		return count;
	}

	public void printMSHR() {
		mshr.printMSHR();
	}
	
	protected void noteInvalidState(String msg) {
		invalidAccesses++;
		
		//System.err.println(msg);
	}

	public void noteMSHRStats() {
		mshr.noteMSHRStats();
	}
	
	public double getAvgNumEventsPendingInMSHR() {
		return mshr.getAvgNumEventsPendingInMSHR();
	}
	
	public double getAvgNumEventsPendingInMSHREntry() {
		return mshr.getAvgNumEventsPendingInMSHREntry();
	}

	public Prefetcher getMyprefetcher() {
		return myprefetcher;
	}

	public void setMyprefetcher(Prefetcher myprefetcher) {
		this.myprefetcher = myprefetcher;
	}
}

class LineBuffer
{
        int maxSize;
        ArrayList<Long> linesInCache;
        ArrayList<Long> PCsThatRequestedTheLine;

        LineBuffer(int maxSize)
        {
                this.maxSize = maxSize;
                linesInCache = new ArrayList<Long>();
                PCsThatRequestedTheLine = new ArrayList<Long>();
        }

        void addToLineBuffer(long lineAddress, long PC)
        {
            //TODO seems like the PC field is unused
                if(linesInCache.contains(lineAddress) == false && linesInCache.size() < maxSize)
                {
                	linesInCache.add(lineAddress);
                	PCsThatRequestedTheLine.add(PC);
                }
        }

        void removeFromLineBuffer(long lineAddress)
        {
                for(int i = 0; i < linesInCache.size(); i++)
                {
                        if(linesInCache.get(i) == lineAddress)
                        {
                                linesInCache.remove(i);
                                PCsThatRequestedTheLine.remove(i);
                                i--;
                        }
                }
        }

        long get(long lineAddress)
        {
                for(int i = 0; i < linesInCache.size(); i++)
                {
                        if(linesInCache.get(i) == lineAddress)
                        {
                                return PCsThatRequestedTheLine.get(i);
                        }
                }
                return -1;
        }

        boolean contains(long lineAddress)
        {
                return linesInCache.contains(lineAddress);
        }

        boolean isFull()
        {
                return linesInCache.size() >= maxSize;
        }
}

/*class LineBuffer
{
        int maxSize;
        ArrayList<CacheLine> linesInCache;

        LineBuffer(int maxSize)
        {
                this.maxSize = maxSize;
                linesInCache = new ArrayList<CacheLine>();
        }

        void addToLineBuffer(long lineAddress, long PC)
        {
            //TODO seems like the PC field is unused
                if(linesInCache.contains(lineAddress) == false && linesInCache.size() < maxSize)
                {
                	CacheLine cl = new CacheLine(false);
                	cl.setAddress(lineAddress << ArchitecturalComponent.getCore(0).getExecEngine().getCoreMemorySystem().getL1Cache().blockSizeBits);
                	cl.setPC(PC);
                	linesInCache.add(cl);
                }                        
        }

        void removeFromLineBuffer(long lineAddress)
        {
                for(int i = 0; i < linesInCache.size(); i++)
                {
                        if(linesInCache.get(i).getAddress() == lineAddress << ArchitecturalComponent.getCore(0).getExecEngine().getCoreMemorySystem().getL1Cache().blockSizeBits)
                        {
                                linesInCache.remove(i);
                                i--;
                        }
                }
        }

        boolean contains(long lineAddress)
        {
        	for(int i = 0; i < linesInCache.size(); i++)
            {
                    if(linesInCache.get(i).getAddress() == lineAddress << ArchitecturalComponent.getCore(0).getExecEngine().getCoreMemorySystem().getL1Cache().blockSizeBits)
                    {
                            return true;
                    }
            }
        	return false;
        }

        CacheLine get(long lineAddress)
        {
        	for(int i = 0; i < linesInCache.size(); i++)
            {
                    if(linesInCache.get(i).getAddress() == lineAddress << ArchitecturalComponent.getCore(0).getExecEngine().getCoreMemorySystem().getL1Cache().blockSizeBits)
                    {
                            return linesInCache.get(i);
                    }
            }
        	return null;
        }

        boolean isFull()
        {
                return linesInCache.size() >= maxSize;
        }
}*/
