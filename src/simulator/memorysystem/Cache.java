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
	protected int numLines[];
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
	protected CacheLine lines[][];
	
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
	public long victimCacheHits = 0;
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

	public String cacheName;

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
	
	private int maximumNumberOfOutstandingWrites;
	protected int numberOfOutstandingWrites;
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
			p0VictimCache = new VictimCache(cacheParameters.victimCacheSize);
		
		blockAddressesPrefetched = new ArrayList<Long>();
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
				handleMemResponse(event);
				break;
			}
			
			case Cache_Line_Migrate_Partition: {
				if(this.isL1cache() && ((AddressCarryingEvent) event).partitionIndex==1 && numPartitions==2 && CoreConfig.migration)
				{
					p0VictimCache.removeFromVictimCache(getLineAddress(addr));
				}
				fillAndSatisfyRequests(addr, ((AddressCarryingEvent) event).partitionIndex,fin);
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
				fillAndSatisfyRequests(addr, whichPartitionToPlaceLine(addr),0);
				return;
			} else {
				event.setEventTime(event.getEventTime() + 1);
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
			}
			else if(event.getRequestType() == RequestType.Mem_Response)
			{
				portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + writeOccupancy[partitionIndex] - writeLatency[0];//write latency of first partition has already been spent
				event.setEventTime(portAvailableAt + writeLatency[partitionIndex] - writeLatency[0]);//write latency of first partition has already been spent
			}
			else if(event.getRequestType() == RequestType.Cache_Line_Migrate_Partition)
			{
				portBusyUntil[partitionIndex][portType][portIndex] = portAvailableAt + writeOccupancy[partitionIndex];
				event.setEventTime(portAvailableAt + writeLatency[partitionIndex]);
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
		
		if(this.isL1cache() && cl!=null && curPartition == 0 ) {
			criticalhits++;
		}
		if(this.isL1cache() && cl!=null && curPartition == 1 ) {
			noncriticalhits++;
		}
		if(this.isL1cache() && numPartitions == 2 && curPartition == 0 && p0VictimCache.contains(getLineAddress(addr))) {
			victimCacheHits++;
		}
		//Finding the value of FoundIn for temporal data in Graph.java.Uncomment when dataline hit from which level cache is to be found..
			
			if(!(this.isIcache()) && requestType == RequestType.Cache_Read )
			{	
				if(cl!=null)
				{ 
					long cacheAdd= getLineAddress(addr);
					if(ReorderBuffer.flag_Read == true) {
						if(this.isL1cache() && curPartition == 0) {
							foundIn = 1; //partition 0
						//	System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr)) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "SRAM");
							String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "SRAM"+"\n";
							ReorderBuffer.writelog(msg);
						}
						if(this.isL1cache() && curPartition == 1){
							foundIn = 2;//partition 1
						//	System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr))+ "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "STT");
						String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "STT"+"\n";
						ReorderBuffer.writelog(msg);
						}
						if(this.isL2cache()) {
							foundIn = 3;
							//System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr)) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L2");
						String msg = sNum +","+String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L2"+"\n";
						ReorderBuffer.writelog(msg);
						}		
						if(this.isSharedCache()){
							foundIn = 4;
							//System.out.println(sNum + "\t"+ foundIn);
							//System.out.println((String.format("0x%016X",addr))+ "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L3");
						String msg = sNum +","+ String.format("0x%016X",addr) + "," + (String.format("0x%016X",cacheAdd)) + "," + foundIn + "," + "L3"+"\n";
							ReorderBuffer.writelog(msg);
						}
					}
					
				}
			
			}
		// IF HIT
		if (cl != null
				|| (this.isL1cache() && numPartitions == 2 && curPartition == 0 && p0VictimCache.contains(getLineAddress(addr)))) 
		{

			hits[curPartition]++;
			cacheHit1(addr, requestType, cl, event, foundIn);//uncomment when foundIn is required & comment cacheHit.
			String cacheAdd= String.format("0x%016X",getLineAddress(addr));
			String Dataline = config.CoreConfig.datalineaddr;
			if(cacheAdd.equals(Dataline)) 
			{
				 msg1 = "given dl found";
			}
			else
			{
				 msg1 = "not the given dl";
				 
			}
				String msg = "@h.access-hit"+"\t"+"line.addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"c.level-"+ this + "\t" + "partition-"+ curPartition + "\t" + "set.no.-"+ set_No+ "\t" + msg1+"\n";
				ReorderBuffer.writelog(msg);
				//cacheHit(addr, requestType, cl, event);
		} 
		else 
		{
//			if(this.isL1cache())
//			{
//				System.out.println("miss : partition " + curPartition);
//			}
			
			misses[curPartition]++;
			String msg = "@h.access-miss"+"\t"+"line.addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"c.level-"+ this + "\t" + "partition-"+ curPartition + "\n";
			ReorderBuffer.writelog(msg);
			curPartition++;
			if(curPartition < numPartitions)
			{
				event.partitionIndex = curPartition;
				scheduleEventForPartition(event);
				//to correct the double counting of stats
				noOfAccesses--;
				noOfRequests--;
				if(event.getRequestType() == RequestType.Cache_Write)
					noOfWritesReceived--;
				//misses[curPartition]--;
				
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
					sendRequestToNextLevel(addr, RequestType.Cache_Read);
				}
				
				mshr.addToMSHR(event);
				
				if(this.myprefetcher != null)
				{
					this.myprefetcher.handleMissAtAddress(addr);
				}
			}
		}
	}

	public ArrayList<Long> blockAddressesPrefetched;

	protected void cacheHit1(long addr, RequestType requestType, CacheLine cl,
			AddressCarryingEvent event, int foundIn) {
		
		int curPartition = event.partitionIndex;
		
		if(blockAddressesPrefetched.contains(getLineAddress(addr)))
		{
			myprefetcher.incrementNumberOfUsefulPrefetches();;
			while(blockAddressesPrefetched.contains(getLineAddress(addr)))
				blockAddressesPrefetched.remove(getLineAddress(addr));
		}
		
		if (requestType == RequestType.Cache_Read) {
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
					sendRequestToNextLevel(addr, RequestType.Cache_Write);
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
	if(config.CoreConfig.migration==true)
		{
			if(this.isL1cache() && numPartitions == 2 )
			{
				/*if(curPartition == 0 && ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(addr)) == 0)
				{
					sr_st_mig++;
					updateStateOfCacheLine(addr, MESI.INVALID);
					AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr);
					migrationEvent.partitionIndex = 1;
					scheduleEventForPartition(migrationEvent);	
				}*/
			
				if(curPartition == 1 && ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(addr)) == 1)
				{
					st_sr_mig++;
					updateStateOfCacheLine(addr, MESI.INVALID);
					AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr, foundIn);
					migrationEvent.partitionIndex = 0;
					scheduleEventForPartition(migrationEvent);						
				}
			}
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
					sendRequestToNextLevel(addr, RequestType.Cache_Write);
				}
				
				if( (cl.getState() == MESI.SHARED || cl.getState() == MESI.EXCLUSIVE)  && 
						(mycoherence!=null)) {
					handleCleanToModified(addr, event);
				}
			}
		} else {
			misc.Error.showErrorAndExit("cache hit unknown event type\n" + event + "\ncache : " + this);
		}
		
		//XXX (hybrid-cache) do we want to do any migrations?
		if(config.CoreConfig.migration==true)
		{
			if(this.isL1cache() && numPartitions == 2 )
			{
				/*if(curPartition == 0 && ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(addr)) == 0)
				{
					sr_st_mig++;
					sttrammigrate=true;
					updateStateOfCacheLine(addr, MESI.INVALID);
					AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr);
					migrationEvent.partitionIndex = 1;
					scheduleEventForPartition(migrationEvent);	
				}*/
			
					if(curPartition == 1 && ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(addr)) == 1)
				{
					st_sr_mig++;
					srammigrate=true;
					updateStateOfCacheLine(addr, MESI.INVALID);
					AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, addr);
					migrationEvent.partitionIndex = 0;
					scheduleEventForPartition(migrationEvent);						
				}
			}
		}
	}
	
	protected int whichPartitionToPlaceLine(long address)
	{
		//XXX (hybrid-cache)
		if (this.isL1cache() && numPartitions == 2
				&& ((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(address)) == 0)
		{
			sttramplaced++;
			return 1;
		}
		else
		{
			sramplaced++;
			return 0;
		}
	}

	protected void handleMemResponse(AddressCarryingEvent memResponseEvent) {
		
		long addr = memResponseEvent.getAddress();
		int foundIn = memResponseEvent.getFoundIn();
		
		//System.out.println("respnse from mm" + "\t"+ String.format("0x%016X",addr));
		if(foundIn == 0 ) {
		//	System.out.println("respnse from mm" + "\t"+ String.format("0x%016X",addr));
			foundIn = 5;
		}
		processReadEventsInMSHR(addr,foundIn); //while the content is being written to the right partition, waiting read requests may be serviced
		/*if(getLineAddress(140724890864448l)==getLineAddress(addr))
		{
			System.out.println("............");
		}*/
		
		int partitionToPlaceLineIn;
		if(memResponseEvent.partitionIndex == 0)
		{
			partitionToPlaceLineIn = whichPartitionToPlaceLine(addr);
			if(partitionToPlaceLineIn != 0)
			{// (hybrid-cache) only write latency of first partition has been spent; to spend write latency of current partition
				memResponseEvent.update(0);
				memResponseEvent.partitionIndex = partitionToPlaceLineIn;
				scheduleEventForPartition(memResponseEvent);
				return;
			}
		}
		else
		{
			partitionToPlaceLineIn = memResponseEvent.partitionIndex;
		}
		
		if(isThereAnUnlockedOrInvalidEntryInCacheSet(addr)) {
			noOfResponsesReceived++;
			if(cachewritemiss || cachereadmiss) {
				toplaceline=true;
			}
			if(this.isL1cache() && this.numPartitions == 2)
			{
				CacheLine cl = this.access(addr, (1 - partitionToPlaceLineIn));
				if(cl != null)
					cl.setState(MESI.INVALID);
			}
			this.fillAndSatisfyRequests(addr, partitionToPlaceLineIn,foundIn);
		} else {
			memResponseEvent.setEventTime(GlobalClock.getCurrentTime()+1);
			this.getEventQueue().addEvent(memResponseEvent);
		}
	}

	public void sendRequestToNextLevel(long addr, RequestType requestType) {
		Cache c = this.nextLevel;
		AddressCarryingEvent event = null;
		String msg = "@s.request"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"cache.level.request.sent-"+ c + "\n";
		ReorderBuffer.writelog(msg);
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

	VictimCache p0VictimCache;
	public void fillAndSatisfyRequests(long addr, int partitionIndex, int fin) {
		CacheLine evictedLine = this.fill(addr, MESI.SHARED, partitionIndex);
		if(this.isL1cache() && evictedLine!=null && partitionIndex==0 && numPartitions==2 && CoreConfig.migration && p0VictimCache.isFull() == false)
		{
			//System.out.println("evicted line"+evictedLine);
			long evictedlineaddr = evictedLine.getAddress();
			//System.out.println("evicted line addr"+evictedlineaddr );
			//String msg = String.format("0x%016X",addr) + getLineAddress(evictedlineaddr) + "\t" + "Evicted line from P0 sent to P1 at Time :" + GlobalClock.getCurrentTime()+ "\n";
			//ReorderBuffer.writelog(msg);
			updateStateOfCacheLine(evictedlineaddr, MESI.INVALID);
			p0VictimCache.addToVictimCache(getLineAddress(evictedlineaddr));
			AddressCarryingEvent migrationEvent = new AddressCarryingEvent(getEventQueue(), 0, this, this, RequestType.Cache_Line_Migrate_Partition, evictedlineaddr, fin);
			migrationEvent.partitionIndex = 1;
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
			sendRequestToNextLevel(addr, RequestType.Cache_Write);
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
			sendRequestToNextLevel(addr, RequestType.Cache_Write);
		}
		
		processEventsInPendingList();
	}
	protected void processReadEventsInMSHR(long addr, int foundIn) {
		LinkedList<AddressCarryingEvent> missList = mshr.removeEventsFromMSHR(addr);
				
		for(AddressCarryingEvent event : missList) {
			
			switch(event.getRequestType()) {
				case Cache_Read: {
					sendAcknowledgement1(event, foundIn);
//					if(this.cacheName.contains("L1"))
//					{
//						System.out.println("process read miss : " + event.serializationID);
//						halfmissList.remove(event);
//					}
					break;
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
			if(mshr.isAddrInMSHR(evictedLine.getAddress())) {
				misc.Error.showErrorAndExit("evicting locked line : " + evictedLine + ". cache : " + this);
			}
			if (mycoherence != null) {
				 AddressCarryingEvent evictEvent = mycoherence.evictedFromCoherentCache(evictedLine.getAddress(), this);
				 mshr.addToMSHR(evictEvent);
			} else if (evictedLine.isModified() && writePolicy == WritePolicy.WRITE_BACK) {
				sendRequestToNextLevel(evictedLine.getAddress(), RequestType.Cache_Write);
			}
			while(blockAddressesPrefetched.contains(getLineAddress(evictedLine.getAddress())))
				blockAddressesPrefetched.remove(getLineAddress(evictedLine.getAddress()));
		}
	}

	private void handleCleanToModified(long addr, AddressCarryingEvent event) {
		if(mycoherence!=null) {
			mycoherence.writeHit(addr, this);
			mshr.addToMSHR(event);
		} else {
			sendRequestToNextLevel(addr, RequestType.Cache_Write);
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
		String msg = "@s.Ack"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(event.getAddress()))+"\t"+"req.byte-"+String.format("0x%016X",event.getAddress())+"\t"+"req.type-"+event.getRequestType()+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"nil"+"\n";
		ReorderBuffer.writelog(msg);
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

	public CacheLine fill(long addr, MESI stateToSet, int partitionIndex) // Returns a copy of the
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
		
		if(fillLine == null)
		{
			// find the LRU non-critical line, if any
			if(this.isL1cache() && numPartitions == 2 && partitionIndex == 0)
			{
				for (int idx = 0; !addressAlreadyPresent && idx < assoc[partitionIndex]; idx++) {
					double minTimeStamp = Double.MAX_VALUE;
					int nextIdx = getNextIdx(startIdx, idx, partitionIndex);
					CacheLine ll = this.lines[partitionIndex][nextIdx];
					if(config.CoreConfig.evictionHybrid==true)//true-NC-LRU in P0, false-LRU in P0
					{
					if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(ll.getAddress())) == 0) 						{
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
					else
					{
						if(mshr.isAddrInMSHR(ll.getAddress())==true) {
							continue;
						}
						if (minTimeStamp > ll.getTimestamp()) {
							minTimeStamp = ll.getTimestamp();
							fillLine = ll;
							set_No = startIdx;
							evict_cond="found LRU line";
							cond3=true;
							//String msg = "@fill- found LRU line in P0"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"requested byte-"+String.format("0x%016X",addr)+"\t"+"request type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other details"+":"+"cache level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set no.-"+ set_No+ "\n";
							//ReorderBuffer.writelog(msg);
							evicted = true;
						}
					}
				}
			}
		}
		//criticality condition in base case - checking. to be kept false when hybrid cache is simulated.
		if(config.CoreConfig.evictionBase==true)
				{
					if (fillLine == null) 
				{
								if(this.isL1cache())
					{
						//evicted = true; // We need eviction in this case
					double minTimeStamp = Double.MAX_VALUE;
					for (int idx = 0; idx < assoc[partitionIndex]; idx++) {
						int index = getNextIdx(startIdx, idx, partitionIndex);
						CacheLine ll = this.lines[partitionIndex][index];							
						if (((OutOrderExecutionEngine)containingMemSys.core.getExecEngine()).criticalitySubsystem.datalinePredictorTable.predict(getLineAddress(ll.getAddress())) == 0) 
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
	}
		// ------- Check if there's an unlocked valid line ---------
		if (fillLine == null) {
			evicted = true; // We need eviction in this case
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
		if(this.isL1cache())
		{
			if(fillLine!=null)
		{
						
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
			String msg = "@fill"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"cache.level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set.no.-"+ set_No+ "\t"+cond+"\t"+reason+"\n";
			ReorderBuffer.writelog(msg);
		}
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
		if(evictedLine!= null) {
			long addrs = evictedLine.getAddress();
			String cacheAdd1= String.format("0x%016X",getLineAddress(addrs));
			String Dataline1 = config.CoreConfig.datalineaddr;
			if(cacheAdd1.equals(Dataline1)) 
			{
				 msg2 = "Given Dataline Evicted";
			}else {
				 msg2 = "Given Dataline not Evicted";
			}
			if(this.isL1cache() )
			{
									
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
			String msg = "@fill"+"\t"+"line_addr-"+String.format("0x%016X",getLineAddress(addr))+"\t"+"req.byte-"+String.format("0x%016X",addr)+"\t"+"req.type-"+"ld/st"+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"cache.level-"+ this + "\t" + "partition-"+ partitionIndex + "\t" + "set.no.-"+ set_No+"\t"+msg2+ "\t"+evict_cond+"\t"+reason+"\n";
			ReorderBuffer.writelog(msg);	
		}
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

class VictimCache
{
	int maxSize;
	ArrayList<Long> linesInCache;
	
	VictimCache(int maxSize)
	{
		this.maxSize = maxSize;
		linesInCache = new ArrayList<Long>();
	}
	
	void addToVictimCache(long evictedLineAddress)
	{
		if(linesInCache.size() < maxSize)
			linesInCache.add(evictedLineAddress);
	}
	
	void removeFromVictimCache(long placedLineAddress)
	{
		if(linesInCache.size() > 0 && linesInCache.get(0) == placedLineAddress)
			linesInCache.remove(0);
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