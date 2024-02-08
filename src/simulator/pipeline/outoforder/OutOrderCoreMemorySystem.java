package pipeline.outoforder;

import java.io.FileWriter;
import java.io.IOException;

import config.CoreConfig;
import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.ExecCompleteEvent;
import generic.GlobalClock;
import generic.RequestType;
import generic.SimulationElement;
import main.ArchitecturalComponent;
import memorysystem.AddressCarryingEvent;
import memorysystem.Cache;
import memorysystem.CoreMemorySystem;
import memorysystem.LSQEntryContainingEvent;
import memorysystem.coherence.Directory;
import pipeline.criticality_subsystem.CriticalitySubsystem;
import pipeline.criticality_subsystem.Graph;
public class OutOrderCoreMemorySystem extends CoreMemorySystem {
	
	OutOrderExecutionEngine containingExecEngine;
	public static FileWriter Cache_LSQ_DetailsLogger;
	public OutOrderCoreMemorySystem(Core core) {
		super(core);
		core.getExecEngine().setCoreMemorySystem(this);
		containingExecEngine = (OutOrderExecutionEngine)core.getExecEngine();
		if(core.getCoreConfig().LogMemorySystemFunctioning == true)
		{
			try {
				Cache_LSQ_DetailsLogger = new FileWriter(core.getCoreConfig().MemorySystemLogFile);
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
	}
	

	
	//To issue the request to instruction cache
	public void issueRequestToInstrCache(long address)
	{
		if(iCache.AMAT != -1)
		{
			AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
					iCache.AMAT*getCore().getStepSize(), iCache, this, RequestType.Mem_Response, address);
			this.getPort().put(addressEvent);
			return;
		}
		
		int tlbMissPenalty = performITLBLookup(address);
		
		AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
			tlbMissPenalty, this, iCache, RequestType.Cache_Read, address);

		//attempt issue to lower level cache
		this.iCache.getPort().put(addressEvent);
	}
	
	public void allocateLSQEntry(boolean isLoad, long address, ReorderBufferEntry robEntry, long sNum , long PC)
	{
		robEntry.setLsqEntry(lsqueue.addEntry(isLoad, address, robEntry, sNum, PC));
	}
	
	//To issue the request to LSQ
	public void issueRequestToLSQ(SimulationElement requestingElement, 
											ReorderBufferEntry robEntry)
	{
		if(robEntry.isOperand1Available() == false ||
						robEntry.isOperand2Available() == false ||
						robEntry.getAssociatedIWEntry() == null ||
						robEntry.getIssued() == false)
		{
			misc.Error.showErrorAndExit("attempting to validate the address of a load/store that hasn't been issued");
		}
		
		if(l1Cache.AMAT == -1)
		{		
			lsqueue.getPort().put(
				new LSQEntryContainingEvent(
						getCore().getEventQueue(),
						lsqueue.getLatencyDelay(), 
						requestingElement,
						lsqueue, 
						RequestType.Tell_LSQ_Addr_Ready,
						robEntry.getLsqEntry(),
						this.coreID));
		}
		else
		{
			lsqueue.getPort().put(
					new LSQEntryContainingEvent(
							getCore().getEventQueue(),
							lsqueue.getLatencyDelay(), 
							requestingElement,
							lsqueue, 
							RequestType.Validate_LSQ_Addr,
							robEntry.getLsqEntry(),
							this.coreID));
		}
	}
	
	//To issue the request directly to L1 cache
	public boolean issueRequestToL1Cache(RequestType requestType, 
											long address, long sNum, long PC)
	{
		if(l1Cache.AMAT != -1)
		{
			if(requestType == RequestType.Cache_Read)
			{
				AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
						l1Cache.AMAT*getCore().getStepSize(), l1Cache, this, RequestType.Mem_Response, address);
				this.getPort().put(addressEvent);
			}
			return true;
		}
		
		AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
			0, this, l1Cache, requestType, address, sNum, PC);		
		
		if(l1Cache.isBusy(address, PC)) {
			return false;
		}
		if(requestType == RequestType.Cache_Write)
		{
			Cache c = l1Cache;
			while(c != null)
			{
				if(c.canCacheAcceptWriteRequest() == false)
					return false;
				
				c = c.nextLevel;
			}
			this.l1Cache.incrementNumberOfOutstandingWrites();
		}
		
		this.l1Cache.getPort().put(addressEvent);		
		if(ArchitecturalComponent.getCore(0).getCoreConfig().LogMemorySystemFunctioning==true)
		{
		String msg = "req.2.l1"+"\t"+"line_addr-"+String.format("0x%016X",(address>>>6))+"\t"+"req.byte-"+String.format("0x%016X",address)+"\t"+"req.type-"+requestType+"\t"+"time-"+GlobalClock.getCurrentTime()+"\t"+"other.details"+":"+"sl.no.-"+sNum+  "\n";
		ReorderBuffer.writelog(msg);
		}
		return true;
	}
	
	//To commit Store in LSQ
	public void issueLSQCommit(ReorderBufferEntry robEntry)
	{
		lsqueue.getPort().put(
				 new LSQEntryContainingEvent(
						getCore().getEventQueue(),
						lsqueue.getLatencyDelay(),
						null,
						lsqueue, 
						RequestType.LSQ_Commit, 
						robEntry.getLsqEntry(),
						this.coreID));
	}
	
	private int performITLBLookup(long address)
	{
		boolean tLBHit = iTLB.searchTLBForPhyAddr(address);
		int missPenalty = 0;
		if(!tLBHit){
			if(sTLB.doesTLBContainEntry(address) == true)
			{
				missPenalty = (int) (sTLB.getLatency() * getCore().getStepSize());
			}
			else
			{
				missPenalty = (int) ((sTLB.getLatency() + sTLB.getMissPenalty()) * getCore().getStepSize());
			}
		}
		
		return missPenalty;
	}

	@Override
	public void handleEvent(EventQueue eventQ, Event event) {
		
		//handle memory response
		
		AddressCarryingEvent memResponse = (AddressCarryingEvent) event;
		long address = memResponse.getAddress();
		int foundIn =memResponse.getFoundIn();
		// Unified cache scenario
		if(iCache==l1Cache)
		{
			containingExecEngine.getFetcher().processCompletionOfMemRequest(address);
			lsqueue.handleMemResponse(address,foundIn);
		}

		//if response comes from iCache, inform fetchunit
		else if(memResponse.getRequestingElement() == iCache)
		{
			containingExecEngine.getFetcher().processCompletionOfMemRequest(address);
		}
		
		//if response comes from l1Cache, inform memunit
		else if(memResponse.getRequestingElement() == l1Cache)
		{
			lsqueue.handleMemResponse(address,foundIn);
		}
		
		else
		{
			misc.Error.showErrorAndExit("mem response received by outordercoreMemSys from unkown object : " + memResponse.getRequestingElement());
		}
	}
	
	public void sendExecComplete(ReorderBufferEntry robEntry)
	{
		getCore().getEventQueue().addEvent(
				new ExecCompleteEvent(
						getCore().getEventQueue(),
						GlobalClock.getCurrentTime() + getCore().getStepSize(),
						null,
						containingExecEngine.getExecuter(),
						RequestType.EXEC_COMPLETE,
						robEntry));
	}

	@Override
	public long getNumberOfMemoryRequests() {
		return getLsqueue().noOfMemRequests;
	}

	@Override
	public long getNumberOfLoads() {
		return getLsqueue().NoOfLd;
	}

	@Override
	public long getNumberOfStores() {
		return getLsqueue().NoOfSt;
	}

	@Override
	public long getNumberOfValueForwardings() {
		return getLsqueue().NoOfForwards;
	}

	@Override
	public void setNumberOfMemoryRequests(long numMemoryRequests) {
		getLsqueue().noOfMemRequests = numMemoryRequests;
	}

	@Override
	public void setNumberOfLoads(long numLoads) {
		getLsqueue().NoOfLd = numLoads;
	}

	@Override
	public void setNumberOfStores(long numStores) {
		getLsqueue().NoOfSt = numStores;
	}

	@Override
	public void setNumberOfValueForwardings(long numValueForwardings) {
		getLsqueue().NoOfForwards = numValueForwardings;
	}



	@Override
	public long getNumberOfSoftwareReadPrefetches() {
		return getLsqueue().NoOfSoftwareReadPrefetch;
	}



	@Override
	public long getNumberOfSoftwareWritePrefetches() {
		return getLsqueue().NoOfSoftwareWritePrefetch;
	}
	
	@Override
	public long getl1ReadAccesses() {
		return Cache.numReadL1;
	}
	@Override
	public void setl1ReadAccesses(long l1readaccess) {
		 Cache.numReadL1 = l1readaccess;
	}
	@Override
	public long getl1WriteAccesses() {
		return Cache.numWriteL1;
	}
	@Override
	public void setl1WriteAccesses(long l1writeaccess) {
		 Cache.numWriteL1 = l1writeaccess;
	}
	@Override
	public long getl2ReadAccesses() {
		return Cache.numReadL2;
	}
	@Override
	public void setl2ReadAccesses(long l2readaccess) {
		 Cache.numReadL2 = l2readaccess;
	}
	@Override
	public long getl2WriteAccesses() {
		return Cache.numWriteL2;
	}
	@Override
	public void setl2WriteAccesses(long l2writeaccess) {
		 Cache.numWriteL2=l2writeaccess;
	}
	@Override
	public long getp0writeHits() {
		return Cache.p0WriteHit;
	}
	@Override
	public void setp0writeHits(long p0writehits) {
		 Cache.p0WriteHit = p0writehits;
	}
	@Override
	public long getp0readHits() {
		return Cache.p0ReadHit;
	}
	@Override
	public  void setp0readHits(long p0readhits) {
		 Cache.p0ReadHit = p0readhits;
	}
	@Override
	public long getp1readHits() {
		return Cache.p1ReadHit;
	}
	@Override
	public void setp1readHits(long p1readhits) {
		 Cache.p1ReadHit = p1readhits;
	}
	@Override
	public long getp1writeHits() {
		return Cache.p1WriteHit;
	}
	@Override
	public void setp1writeHits(long p1writehits) {
		Cache.p1WriteHit = p1writehits ;
	}
	@Override
	public long getp1writeMiss() {
		return Cache.p1WriteMiss;
	}
	@Override
	public void setp1writeMiss(long p1writemiss) {
		Cache.p1WriteMiss = p1writemiss;
	}
	@Override
	public long getl2writeHits() {
		return Cache.l2WriteHit;
	}
	@Override
	public void setl2writeHits(long l2writehits) {
		 Cache.l2WriteHit = l2writehits;
	}
	@Override
	public long getp0p1migs() {
		return Cache.p0p1Migration;
	}
	@Override
	public void setp0p1migs(long p0p1migs) {
		Cache.p0p1Migration = p0p1migs ;
	}
	@Override
	public long getp1p0migs() {
		return Cache.p1p0Migration;
	}
	@Override
	public void setp1p0migs(long p1p0migs) {
		Cache.p1p0Migration = p1p0migs ;
	}
	@Override
	public long getp0p1evicts() {
		return Cache.p0p1Eviction;
	}
	@Override
	public void setp0p1evicts(long p0p1evicts) {
		Cache.p0p1Eviction = p0p1evicts;
	}
	@Override
	public long getl2p0placed() {
		return Cache.l2p0NewLine;
	}
	@Override
	public void setl2p0placed(long l2p0placed) {
		 Cache.l2p0NewLine = l2p0placed;
	}
	@Override
	public long getl2p1placed() {
		return Cache.l2p1NewLine;
	}
	@Override
	public void setl2p1placed(long l2p1placed) {
		 Cache.l2p1NewLine = l2p1placed;
	}
	@Override
	public long getl3l2placed() {
		return Cache.l3l2NewLine;
	}
	@Override
	public void setl3l2placed(long l3l2placed) {
		 Cache.l3l2NewLine = l3l2placed;
	}
	
	
	@Override
	public long gettotalpredictions() {
		return Graph.totalpredictions;
	}
	@Override
	public long gettotalcriticalloads() {
		return Graph.criticalloads;
	}
	@Override
	public long gettotalnoncriticalloads() {
		return Graph.noncriticalloads;
	}
	@Override
	public long gettotalcriticalloadspredictions() {
		return Graph.criticpredictions;
    }
	@Override
	public long gettotalnoncriticalloadspredictions() {
		return Graph.noncriticpredictions;
    }
	@Override
	public void settotalpredictions(long numpredictions) {
		Graph.totalpredictions = numpredictions;
	}
	@Override
	public void settotalcriticalloads(long numcriticalloads) {
		Graph.criticalloads = numcriticalloads;
	}
	@Override
	public void settotalnoncriticalloads(long numnoncriticalloads) {
		Graph.noncriticalloads = numnoncriticalloads;
	}
	@Override
	public void settotalcriticalloadspredictions(long numcriticalpredictions) {
		Graph.criticpredictions = numcriticalpredictions;
	}
	@Override
	public void settotalnoncriticalloadspredictions(long numnoncriticalpredictions) {
		Graph.noncriticpredictions = numnoncriticalpredictions;
	}
}

