package pipeline.multi_issue_inorder;

import config.SimulationConfig;
import generic.Core;
import generic.Event;
import generic.EventQueue;
import generic.RequestType;
import memorysystem.AddressCarryingEvent;
import memorysystem.Cache;
import memorysystem.CoreMemorySystem;

public class InorderCoreMemorySystem_MII extends CoreMemorySystem {
	
	MultiIssueInorderExecutionEngine containingExecEngine;
	public long numOfLoads=0;
	public long numOfStores=0;
	public long NoOfSoftwareReadPrefetch = 0;
	public long NoOfSoftwareWritePrefetch = 0;
	public InorderCoreMemorySystem_MII(Core core)
	{
		super(core);
		core.getExecEngine().setCoreMemorySystem(this);
		containingExecEngine = (MultiIssueInorderExecutionEngine)core.getExecEngine();
	}
	
	//To issue the request directly to L1 cache
	//missPenalty field has been added to accomodate the missPenalty incurred due to TLB miss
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
		
		MultiIssueInorderPipeline inorderPipeline = (MultiIssueInorderPipeline)core.getPipelineInterface();

		int tlbMissPenalty = performDTLBLookup(address, inorderPipeline);
		
		AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
			tlbMissPenalty, this, l1Cache, requestType, address);
		
		if(l1Cache.isBusy(address)) {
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
		
		containingExecEngine.updateNoOfMemRequests(1);
		if(requestType == RequestType.Cache_Read) {
			containingExecEngine.updateNoOfLd(1);
		} else if(requestType == RequestType.Cache_Write) {
			containingExecEngine.updateNoOfSt(1);
		}
		
		return true;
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
		
		MultiIssueInorderPipeline inorderPipeline = (MultiIssueInorderPipeline)core.getPipelineInterface();
		
		int tlbMissPenalty = performITLBLookup(address, inorderPipeline);
		
		AddressCarryingEvent addressEvent = new AddressCarryingEvent(getCore().getEventQueue(),
			tlbMissPenalty, this, iCache, RequestType.Cache_Read, address);
		
		//attempt issue to lower level cache
		this.iCache.getPort().put(addressEvent);
	}
	
	private int performITLBLookup(long address, MultiIssueInorderPipeline inorderPipeline)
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
	
	private int performDTLBLookup(long address, MultiIssueInorderPipeline inorderPipeline)
	{
		boolean tLBHit = dTLB.searchTLBForPhyAddr(address);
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
		
		// Unified cache scenario
		if(iCache==l1Cache)
		{
			containingExecEngine.getFetchUnitIn().processCompletionOfMemRequest(address);
			containingExecEngine.getMemUnitIn().processCompletionOfMemRequest(address);
		}

		//if response comes from iCache, inform fetchunit
		else if(memResponse.getRequestingElement() == iCache)
		{
			// iMissStatusHoldingRegister.removeRequestsByAddress(memResponse);
			containingExecEngine.getFetchUnitIn().processCompletionOfMemRequest(address);
		}
		
		//if response comes from l1Cache, inform memunit
		else if(memResponse.getRequestingElement() == l1Cache)
		{
			// L1MissStatusHoldingRegister.removeRequestsByAddress(memResponse);
			containingExecEngine.getMemUnitIn().processCompletionOfMemRequest(address);
		}
		
		else
		{
			System.out.println("mem response received by inordercoreMemSys from unkown object : " + memResponse.getRequestingElement());
		}
	}

	
	@Override
	public long getNumberOfMemoryRequests() {
		return containingExecEngine.noOfMemRequests;
	}

	@Override
	public long getNumberOfLoads() {
		return containingExecEngine.noOfLd;
	}

	@Override
	public long getNumberOfStores() {
		return containingExecEngine.noOfSt;
	}

	@Override
	public long getNumberOfValueForwardings() {
		return 0;
	}

	@Override
	public void setNumberOfMemoryRequests(long numMemoryRequests) {
		containingExecEngine.noOfMemRequests = numMemoryRequests;
	}

	@Override
	public void setNumberOfLoads(long numLoads) {
		containingExecEngine.noOfLd = numLoads;
	}

	@Override
	public void setNumberOfStores(long numStores) {
		containingExecEngine.noOfSt = numStores;
	}

	@Override
	public void setNumberOfValueForwardings(long numValueForwardings) {
		
	}

	@Override
	public long getNumberOfSoftwareReadPrefetches() {
		return NoOfSoftwareReadPrefetch;
	}

	@Override
	public long getNumberOfSoftwareWritePrefetches() {
		return NoOfSoftwareWritePrefetch;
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
		return containingExecEngine.noOfpredictions;
	}
	@Override
	public long gettotalcriticalloads() {
		return containingExecEngine.noOfcriticalloads;
	}
	@Override
	public long gettotalnoncriticalloads() {
		return containingExecEngine.noOfnoncriticalloads;
	}
	@Override
	public long gettotalcriticalloadspredictions() {
		return containingExecEngine.noOfcriticalloadpredictions;
    }
	@Override
	public long gettotalnoncriticalloadspredictions() {
		return containingExecEngine.noOfnoncriticalloadpredictions;
    }
	@Override
	public void settotalpredictions(long numpredictions) {
		containingExecEngine.noOfpredictions = numpredictions;
	}
	@Override
	public void settotalcriticalloads(long numcriticalloads) {
		containingExecEngine.noOfcriticalloads = numcriticalloads;
	}
	@Override
	public void settotalnoncriticalloads(long numnoncriticalloads) {
		containingExecEngine.noOfnoncriticalloads = numnoncriticalloads;
	}
	@Override
	public void settotalcriticalloadspredictions(long numcriticalpredictions) {
		containingExecEngine.noOfcriticalloadpredictions = numcriticalpredictions;
	}
	@Override
	public void settotalnoncriticalloadspredictions(long numnoncriticalpredictions) {
		containingExecEngine.noOfnoncriticalloadpredictions = numnoncriticalpredictions;
	}
}
