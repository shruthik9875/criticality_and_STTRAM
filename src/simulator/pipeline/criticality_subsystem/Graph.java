package pipeline.criticality_subsystem;

import java.io.FileWriter;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;

import config.SimulationConfig;
import generic.Core;
import generic.Instruction;
import generic.OperationType;
import main.ArchitecturalComponent;
import pipeline.outoforder.OutOrderExecutionEngine;
import pipeline.outoforder.ReorderBufferEntry;
import pipeline.outoforder.ReorderBuffer;
import config.CoreConfig;
public class Graph {
	public CriticalitySubsystem criticalitySubsystem;
	public GraphModel graphModel;
	public int windowSize;
	Node nodes[];
	int edges[][];
	
	Core containingCore;
	long coreStepSize;
	int decodeWidth;
	int commitWidth;
	int iCacheLatency;
	int ROBSize;
	int count;
	int insertCounter;
	
	int slack=0;
	public static long criticalloads=0;
	public static long noncriticalloads=0;
	public static long totalpredictions=0;
	public static long criticpredictions=0;
	public static long noncriticpredictions=0;
	
	public long memadd;
	public long cacheadd;
	public boolean linecriticality=false;
	
	HashMap<Long, SlackCounters> slackCountsForDump;
	int slideCount;
	
	public int startIndex, endIndex, increment;
	
	public static FileWriter loadDetailsLogger;
	
	public Graph(GraphModel graphModel, int windowSize, Core containingCore)
	{
		this.graphModel = graphModel;
		
		this.containingCore = containingCore;
		this.coreStepSize = containingCore.getStepSize();
		this.decodeWidth = containingCore.getDecodeWidth();
		this.commitWidth = containingCore.getRetireWidth();
		this.iCacheLatency = containingCore.getCoreConfig().getICacheLatency();
		this.ROBSize = containingCore.getCoreConfig().ROBSize;
		
		if(graphModel == GraphModel.Fields)
		{
			this.windowSize = 3*windowSize;
			startIndex = this.windowSize - ROBSize*3 + 1;
			increment = 3;
			endIndex = this.windowSize;
		}
		else
		{
			this.windowSize = windowSize;
			startIndex = this.windowSize - ROBSize;
			increment = 1;
			endIndex = this.windowSize;
		}
		
		nodes = new Node[this.windowSize];
		for(int i = 0; i < this.windowSize; i++)
		{
			nodes[i] = new Node();
		}
		//	nodes[i].robEntry.setInstruction(new Instruction());
		edges = new int[this.windowSize][];
		for(int i = 0; i < this.windowSize; i++)
		{
			edges[i] = new int[this.windowSize];
			for(int j = 0; j < this.windowSize; j++)
			{
				edges[i][j] = -1;
			}
		}
		
		this.containingCore = containingCore;
		this.coreStepSize = containingCore.getStepSize();
		this.decodeWidth = containingCore.getDecodeWidth();
		this.commitWidth = containingCore.getRetireWidth();
		this.iCacheLatency = containingCore.getCoreConfig().getICacheLatency();
		this.ROBSize = containingCore.getCoreConfig().ROBSize;
		
		insertCounter = 0;
		
		if(containingCore.getCoreConfig().criticalityDump)
			slackCountsForDump = new HashMap<Long, SlackCounters>();
		if(containingCore.getCoreConfig().LogPerLoadSummaries==true)
		{
			try {
				loadDetailsLogger = new FileWriter(containingCore.getCoreConfig().PerLoadSummaryFile);
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
	}
	
	public void slideWindow()
	{
		if(containingCore.getCoreConfig().graphSnapshot)
		{
			slideCount++;
			if(slideCount == 134000/*25000*/) //roughly 30M instructions when window size is 448
			{
				graphSnapshot();
			}
		}
		
		int shiftValue = ROBSize;
		if(graphModel == GraphModel.Fields)
			shiftValue = ROBSize*3;
		
		for(int i = 0; i < windowSize - shiftValue; i++)
		{
			nodes[i].robEntry.copy(nodes[i+shiftValue].robEntry);
			nodes[i].weight = nodes[i+shiftValue].weight;
		}
		insertCounter = windowSize - shiftValue;
		
		for(int i = 0; i < this.windowSize; i++)
		{
			for(int j = 0; j < this.windowSize; j++)
			{
				edges[i][j] = -1;
			}
			
			nodes[i].ASAPSchedule = -1;
			nodes[i].localALAPSchedule = Integer.MAX_VALUE;
			nodes[i].globalALAPSchedule = Integer.MAX_VALUE;
			nodes[i].localSlack = -1;
			nodes[i].globalSlack = -1;
			nodes[i].apportionedSlack = -1;
		}
	}
	
	public void insert(ReorderBufferEntry newEntry)
	{
		nodes[insertCounter].robEntry.copy(newEntry);
		nodes[insertCounter].weight = (int)((nodes[insertCounter].robEntry.executionCompleteTime - nodes[insertCounter].robEntry.issueTime)/coreStepSize);
		if(graphModel == GraphModel.Proposed5)
			nodes[insertCounter].weight = 5; // approx = (0.85 * L1 latency + 0.15 * L2 latency)
//		if(graphModel == GraphModel.Proposed6) TODO
//			nodes[insertCounter].weight = 
		if(nodes[insertCounter].weight < 0)
			nodes[insertCounter].weight = 0;
		insertCounter++;
		
		if(graphModel == GraphModel.Fields)
		{
			nodes[insertCounter-1].weight = 0;
			
			nodes[insertCounter].robEntry.copy(newEntry);
			nodes[insertCounter].weight = 0;
			insertCounter++;
			
			nodes[insertCounter].robEntry.copy(newEntry);
			nodes[insertCounter].weight = 0;
			insertCounter++;
		}
	}
	
	public boolean isWindowFull()
	{
		return (insertCounter >= windowSize);
	}
	
	public void computeEdges()
	{
		switch(graphModel)
		{
			case Fields:
			{
				//D-D edges
				for(int i = 0; i < insertCounter - 3; i = i + 3)
				{
					if((i+3)%(3*decodeWidth) == 0)
					{
						edges[i][i+3] = 1;
					}
					else
					{
						edges[i][i+3] = 0;
					}
				}
				
				//C-D edges
				for(int i = 2; i < insertCounter - ROBSize*3 + 2; i = i + 3)
				{
					edges[i][i + ROBSize * 3 - 2] = 0;
				}
				
				//E-D edges
				for(int i = 1; i < insertCounter - 3; i = i + 3)
				{
					if(nodes[i].robEntry.isMispredictedBranch)
					{
						edges[i][i+2] = iCacheLatency;
					}
				}
				
				//D-E edges
				for(int i = 0; i < insertCounter; i = i + 3)
				{
					edges[i][i+1] = 1;
				}
				
				//E-E edges
				for(int i = 1; i < insertCounter; i = i + 3)
				{
					ReorderBufferEntry source = nodes[i].robEntry;
					
					if(source.getInstruction().getOperationType() == OperationType.branch
							|| source.getInstruction().getOperationType() == OperationType.jump)
					{
						continue;
					}
					
					for(int j = i + 3; j < insertCounter; j = j + 3)
					{
						ReorderBufferEntry dest = nodes[j].robEntry;
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to same architectural register */
									(source.getInstruction().getDestinationOperand() != null && dest.getInstruction().getDestinationOperand() != null)
									&& (source.getInstruction().getDestinationOperand().isIntegerRegisterOperand() || source.getInstruction().getDestinationOperand().isFloatRegisterOperand())
									&& source.getInstruction().getDestinationOperand().getOperandType() == dest.getInstruction().getDestinationOperand().getOperandType()
										&& source.getInstruction().getDestinationOperand().getValue() == dest.getInstruction().getDestinationOperand().getValue()))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to the same memory address */
									(source.getInstruction().getOperationType() == OperationType.store
									&& dest.getInstruction().getOperationType() == OperationType.store
									&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* register dependency */
									(source.getPhysicalDestinationRegister() != -1
										&& (source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg1()
											|| source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg2()
											|| source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg1()
											|| source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg2()))
									|| /* memory dependency */
									(source.getInstruction().getOperationType() == OperationType.store
										&& dest.getInstruction().getOperationType() == OperationType.load
										&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())
									))
						{
							edges[i][j] = (int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize) - 1;
						}
					}
				}
				
				//E-C edges
				for(int i = 1; i < insertCounter; i = i + 3)
				{
					edges[i][i+1] = (int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize);
				}
				
				//C-C edges
				for(int i = 2; i < insertCounter - 3; i = i + 3)
				{
					if((i+1)%(3*commitWidth) == 0)
					{
						edges[i][i+3] = 1;
					}
					else
					{
						edges[i][i+3] = 0;
					}
				}
				break;
			}
			
			case Proposed1:
			case Proposed2:
			case Proposed3:
			case Proposed4:
			case Proposed5:
			case Proposed6:
			case Proposed7:
			{
				//data dependency
				for(int i = 0; i < insertCounter; i = i + 1)
				{
					ReorderBufferEntry source = nodes[i].robEntry;
					for(int j = i + 1; j < insertCounter; j = j + 1)
					{
						ReorderBufferEntry dest = nodes[j].robEntry;
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to same architectural register */
									(source.getInstruction().getDestinationOperand() != null && dest.getInstruction().getDestinationOperand() != null)
									&& (source.getInstruction().getDestinationOperand().isIntegerRegisterOperand() || source.getInstruction().getDestinationOperand().isFloatRegisterOperand())
									&& source.getInstruction().getDestinationOperand().getOperandType() == dest.getInstruction().getDestinationOperand().getOperandType()
										&& source.getInstruction().getDestinationOperand().getValue() == dest.getInstruction().getDestinationOperand().getValue()))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* another instruction writing to the same memory address */
									(source.getInstruction().getOperationType() == OperationType.store
									&& dest.getInstruction().getOperationType() == OperationType.store
									&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())))
						{
							break;
						}
						
						if(source.getThreadID() == dest.getThreadID()
								&& (/* register dependency */
									(source.getPhysicalDestinationRegister() != -1
										&& (source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg1()
											|| source.getPhysicalDestinationRegister() == dest.getOperand1PhyReg2()
											|| source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg1()
											|| source.getPhysicalDestinationRegister() == dest.getOperand2PhyReg2()))
									|| /* memory dependency */
									(source.getInstruction().getOperationType() == OperationType.store
										&& dest.getInstruction().getOperationType() == OperationType.load
										&& source.getInstruction().getSourceOperand1MemValue() == dest.getInstruction().getSourceOperand1MemValue())
									))
						{
							edges[i][j] = 0; //edge of zero weight
						}
					}
				}
				
				//control dependency
				//TODO Proposed7
				for(int i = 0; i < insertCounter-1; i++)
				{
					if(nodes[i].robEntry.isMispredictedBranch)
					{
						edges[i][i+1] = 0;
					}
				}
				
				//total store order
				if(graphModel != GraphModel.Proposed2 && graphModel != GraphModel.Proposed4)//TODO Proposed 5, 6, 7
				{
					for(int i = 0; i < insertCounter; i++)
					{
						if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.store)
						{
							for(int j = i + 1; j < insertCounter; j++)
							{
								if(nodes[j].robEntry.getInstruction().getOperationType() == OperationType.store)
								{
									edges[i][j] = 0;
									break;
								}
							}
						}
					}
				}
				
				//store to an address must happen after an earlier load to the same address
				if(graphModel != GraphModel.Proposed3 && graphModel != GraphModel.Proposed4)//TODO Proposed 5, 6, 7
				{
					for(int i = 0; i < insertCounter; i++)
					{
						if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
						{
							for(int j = i + 1; j < insertCounter; j++)
							{
								if(nodes[j].robEntry.getInstruction().getOperationType() == OperationType.store
										&& nodes[i].robEntry.getInstruction().getSourceOperand1MemValue() == nodes[j].robEntry.getInstruction().getSourceOperand1MemValue())
								{
									edges[i][j] = 0;
								}
							}
						}
					}
				}
				break;
			}
		}
	}
	
	public void computeCriticality()
	{
		//for fields, path comprises of edge weights only
		//for proposed ones, path comprises of both node and edge weights
		
		int ASAPGraphRuntime = -1;
		for(int i = 0; i < windowSize; i++)
		{
			computeASAPSchedule(i);
			if(nodes[i].ASAPSchedule + nodes[i].weight > ASAPGraphRuntime)
				ASAPGraphRuntime = nodes[i].ASAPSchedule + nodes[i].weight;
		}
		
		for(int i = windowSize - 1; i >= 0; i--)
		{
			computeGlobalALAPSchedule(i, ASAPGraphRuntime);
		}
		
		for(int i = windowSize - 1; i >= 0; i--)
		{
			computeLocalALAPSchedule(i, ASAPGraphRuntime);
		}
		
		int startIndex, increment;
		if(graphModel == GraphModel.Fields)
		{
			startIndex = windowSize/2 + 1;
			increment = 3;
		}
		else
		{
			startIndex = windowSize;
			increment = 1;
		}
		for(int i = 0; i < windowSize; i = i + 1)
		{
			nodes[i].globalSlack = nodes[i].globalALAPSchedule - nodes[i].ASAPSchedule;
			nodes[i].localSlack = nodes[i].localALAPSchedule - nodes[i].ASAPSchedule;
		}
		
		computeApportionedSlack();
		
		for(int i = startIndex; i < endIndex; i = i + increment)
		{	
			if(containingCore.getCoreConfig().criticalityDump)
			{
				if(slackCountsForDump.containsKey(nodes[i].robEntry.getInstruction().getCISCProgramCounter()) == false)
				{
					SlackCounters newCounter = new SlackCounters();
					slackCountsForDump.put(nodes[i].robEntry.getInstruction().getCISCProgramCounter(), newCounter);
					newCounter.operation = nodes[i].robEntry.getInstruction().getOperationType().toString();
				}
				
				SlackCounters counter = slackCountsForDump.get(nodes[i].robEntry.getInstruction().getCISCProgramCounter());
				counter.numDynamicInstances++;
				if(nodes[i].globalSlack < SlackCounters.counterSize)
					counter.globalSlackCounts[nodes[i].globalSlack]++;
				else
					counter.globalSlackCounts[SlackCounters.counterSize-1]++;
				if(nodes[i].localSlack < SlackCounters.counterSize)
					counter.localSlackCounts[nodes[i].localSlack]++;
				else
					counter.localSlackCounts[SlackCounters.counterSize-1]++;
				if(nodes[i].apportionedSlack < SlackCounters.counterSize)
					counter.apportionedSlackCounts[nodes[i].apportionedSlack]++;
				else
					counter.apportionedSlackCounts[SlackCounters.counterSize-1]++;
			}
			if(nodes[i].robEntry.getInstruction().getOperationType()==OperationType.load)
			{
				memadd= nodes[i].robEntry.getInstruction().getSourceOperand1MemValue();
				cacheadd=containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(memadd);
				slack=nodes[i].globalSlack;
				//foundIn = In which level of Cache the dataline was found; 1 = SRAM, 2 = STTRAM, 3 = L2, 4 = L3, 5 = Main Memory, 6 = LSQ Forwarding
				//uncomment below section for writing the temporal data to file
				int foundIn = nodes[i].robEntry.getExecutedFrom();
				
				if(containingCore.getCoreConfig().LogPerLoadSummaries
						&& (nodes[i].robEntry.getInstruction().getSerialNo()>=1000000 && nodes[i].robEntry.getInstruction().getSerialNo()<=1100000)) {
					//System.out.println("foundIN"+"\t"+ foundIn +"\t"+ nodes[i].robEntry.getInstruction().getSerialNo());
					try {
						
						loadDetailsLogger.write((String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()))+ ",");
						loadDetailsLogger.write((String.valueOf(nodes[i].robEntry.getInstruction().getOperationType()))+",");
						loadDetailsLogger.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())) + ",");
						loadDetailsLogger.write(String.format("0x%016X",memadd) + ",");
						loadDetailsLogger.write(String.format("0x%016X",cacheadd) + ",");
						loadDetailsLogger.write(String.valueOf(slack) + ",");
						//loadDetailsLogger.write(String.valueOf(foundIn));
						loadDetailsLogger.write(String.valueOf(nodes[i].robEntry.getExecutedFrom()));
						loadDetailsLogger.write("\n");
					} catch (IOException e) {
						e.printStackTrace();
					}
				}
				
				//criticality predictor stats
				totalpredictions++;
				if(slack < ArchitecturalComponent.getCore(0).getCoreConfig().gslack) 
				{
						criticalloads++;
						//System.out.println("critical loads increment="+criticalloads);
						linecriticality=true;
						if(CriticalitySubsystem.datalinePredictorTable.predict(cacheadd) == 1) 
						{
						criticpredictions++;
						//System.out.println("increment critic prediction="+criticpredictions);
						}
				}

					else 	
					{
						noncriticalloads++;
						//System.out.println("non critical loads increment="+noncriticalloads);
						linecriticality=false;

						if(CriticalitySubsystem.datalinePredictorTable.predict(cacheadd) == 0) 
						{
							noncriticpredictions++;
							//System.out.println("increment noncritic prediction="+noncriticpredictions);
						}

					}


				}
			ReorderBufferEntry re = nodes[i].robEntry;
			if(nodes[i].globalSlack < (re.executionCompleteTime - re.issueTime)/ArchitecturalComponent.getCore(0).getStepSize())
			{
				opPenalty = opPenalty + (re.executionCompleteTime - re.issueTime)/ArchitecturalComponent.getCore(0).getStepSize() - nodes[i].globalSlack;
				if(re.getInstruction().getOperationType() == OperationType.load)
					memOpPenalty = memOpPenalty + (re.executionCompleteTime - re.issueTime)/ArchitecturalComponent.getCore(0).getStepSize() - nodes[i].globalSlack;
			}
		}

		if(graphModel != GraphModel.Fields) //TODO sanity check 1 case happens often in fields. assumed as sane. needs more thought!
		{
			for(int i = startIndex; i < windowSize-1; i = i + increment)
			{
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.loadAGU
						&& nodes[i].globalSlack < nodes[i+increment].globalSlack)
				{
					System.out.println("sanity check 1");
					graphSnapshot();
				}
			}
		}
		
		for(int i = startIndex; i < windowSize-1; i = i + increment)
		{
			if(nodes[i].globalSlack < nodes[i].localSlack)
			{
				System.out.println("sanity check 2");
				graphSnapshot();
			}
		}
	}
	long baseTime = -1;
	public double opPenalty = 0.0;
	public double memOpPenalty = 0.0;
	
	void computeASAPSchedule(int nodeIndex)
	{
		if(nodes[nodeIndex].ASAPSchedule > -1)
			return;
		
		for(int i = 0; i < nodeIndex; i++)
		{
			if(edges[i][nodeIndex] != -1)
			{
				if(nodes[i].ASAPSchedule == -1)
				{//don't see the code ever coming here
					System.out.println("should we be here?");
					computeASAPSchedule(i);
				}
				
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].ASAPSchedule + edges[i][nodeIndex] > nodes[nodeIndex].ASAPSchedule)
					{
						nodes[nodeIndex].ASAPSchedule = nodes[i].ASAPSchedule + edges[i][nodeIndex]; 
					}
				}
				else
				{
					if(nodes[i].ASAPSchedule + nodes[i].weight + edges[i][nodeIndex] > nodes[nodeIndex].ASAPSchedule)
					{
						nodes[nodeIndex].ASAPSchedule = nodes[i].ASAPSchedule + nodes[i].weight + edges[i][nodeIndex]; 
					}
				}				
			}
		}
		
		if(nodes[nodeIndex].ASAPSchedule == -1)
			nodes[nodeIndex].ASAPSchedule = 0;
	}
	
	void computeGlobalALAPSchedule(int nodeIndex, int ASAPGraphRuntime)
	{
		if(nodes[nodeIndex].globalALAPSchedule < Integer.MAX_VALUE)
			return;
		
		for(int i = windowSize - 1; i > nodeIndex; i--)
		{
			if(edges[nodeIndex][i] != -1)
			{
				if(nodes[i].globalALAPSchedule == Integer.MAX_VALUE)
				{//don't see the code ever coming here
					System.out.println("should we be here?");
					computeGlobalALAPSchedule(i, ASAPGraphRuntime);
				}
				
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].globalALAPSchedule - edges[nodeIndex][i] < nodes[nodeIndex].globalALAPSchedule)
					{
						nodes[nodeIndex].globalALAPSchedule = nodes[i].globalALAPSchedule - edges[nodeIndex][i]; 
					}
				}
				else
				{
					if(nodes[i].globalALAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i] < nodes[nodeIndex].globalALAPSchedule)
					{
						nodes[nodeIndex].globalALAPSchedule = nodes[i].globalALAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i]; 
					}
				}
			}
		}
		
		if(nodes[nodeIndex].globalALAPSchedule == Integer.MAX_VALUE)
		{
			if(graphModel == GraphModel.Fields)
				nodes[nodeIndex].globalALAPSchedule = ASAPGraphRuntime;
			else
				nodes[nodeIndex].globalALAPSchedule = ASAPGraphRuntime - nodes[nodeIndex].weight;
		}
	}
	
	void computeLocalALAPSchedule(int nodeIndex, int ASAPGraphRuntime)
	{
		if(nodes[nodeIndex].localALAPSchedule < Integer.MAX_VALUE)
			return;
		
		for(int i = windowSize - 1; i > nodeIndex; i--)
		{
			if(edges[nodeIndex][i] != -1)
			{
				if(graphModel == GraphModel.Fields)
				{
					if(nodes[i].ASAPSchedule - edges[nodeIndex][i] < nodes[nodeIndex].localALAPSchedule)
					{
						nodes[nodeIndex].localALAPSchedule = nodes[i].ASAPSchedule - edges[nodeIndex][i]; 
					}
				}
				else
				{
					if(nodes[i].ASAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i] < nodes[nodeIndex].localALAPSchedule)
					{
						nodes[nodeIndex].localALAPSchedule = nodes[i].ASAPSchedule - nodes[nodeIndex].weight - edges[nodeIndex][i]; 
					}
				}
			}
		}
		
		if(nodes[nodeIndex].localALAPSchedule == Integer.MAX_VALUE)
		{
			if(graphModel == GraphModel.Fields)
				nodes[nodeIndex].localALAPSchedule = ASAPGraphRuntime;
			else
				nodes[nodeIndex].localALAPSchedule = ASAPGraphRuntime - nodes[nodeIndex].weight;
		}
	}
	
	void computeApportionedSlack()
	{
		//looking at memory oriented optimizations
		
		switch(containingCore.getCoreConfig().apportioningStrategy)
		{
		case None:
		{
			for(int i = 0; i < windowSize; i++)
				nodes[i].apportionedSlack = 0;
			break;
		}
		
		case FixedConstantSlack :
		{
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			
			int startIndex = 0, increment = 1;
			if(graphModel == GraphModel.Fields)
			{
				startIndex = 1;
				increment = 3;
			}
			
			for(int i = startIndex; i < windowSize; i = i + increment)
			{
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
				{
					int slackApportionedInMaxSlackApportionedIncomingPath = slackApportionedInMaxSlackApportionedIncomingPath(i);
					if(nodes[i].globalSlack > dataAccessHeirarchyLatency + slackApportionedInMaxSlackApportionedIncomingPath)
					{
						nodes[i].apportionedSlack = dataAccessHeirarchyLatency;						
					}
					else
					{
						nodes[i].apportionedSlack = 0;
					}
				}
				else
				{
					nodes[i].apportionedSlack = 0;
				}
			}
			
			break;
		}
		
		case FixedEquallyApportioned:
		{
			
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			
			int startIndex = 0, increment = 1;
			if(graphModel == GraphModel.Fields)
			{
				startIndex = 1;
				increment = 3;
			}
			
			for(int i = startIndex; i < windowSize; i = i + increment)
			{
				if(nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load
						&& nodes[i].globalSlack > dataAccessHeirarchyLatency)
				{
					int numLoadsInMaxLoadPath = numLoadsInMaxLoadOutgoingPath(i) + numLoadsInMaxLoadIncomingPath(i);
					nodes[i].apportionedSlack = nodes[i].globalSlack / numLoadsInMaxLoadPath;
				}
				else
				{
					nodes[i].apportionedSlack = 0;
				}
			}
			
			break;
		}
		
		case Adaptive: /*TODO*/return;
		}
	}
	
	int numLoadsInMaxLoadOutgoingPath(int nodeIndex)
	{
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i < windowSize; i = i + increment)
		{	
			if(edges[nodeIndex][i] > -1)
			{
				int numLoadsInThisChildsPath = numLoadsInMaxLoadOutgoingPath(i);
				if(numLoadsInThisChildsPath > numLoads)
					numLoads = numLoadsInThisChildsPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			numLoads += 1;
		}
		
		return numLoads;
	}
	
	int numLoadsInMaxLoadIncomingPath(int nodeIndex)
	{
		int numLoads = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i >= 0; i = i - increment)
		{	
			if(edges[i][nodeIndex] > -1)
			{
				int numLoadsInThisParentsPath = numLoadsInMaxLoadIncomingPath(i);
				if(numLoadsInThisParentsPath > numLoads)
					numLoads = numLoadsInThisParentsPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			numLoads += 1;
		}
		
		return numLoads;
	}
	
	int slackApportionedInMaxSlackApportionedIncomingPath(int nodeIndex)
	{
		int slackApportioned = 0;
		
		int increment = 1;
		if(graphModel == GraphModel.Fields)
		{
			increment = 3;
		}
		
		for(int i = nodeIndex; i >= 0; i = i - increment)
		{	
			if(edges[i][nodeIndex] > -1)
			{
				int slackApportionedInMaxSlackApportionedIncomingPath = slackApportionedInMaxSlackApportionedIncomingPath(i);
				if(slackApportionedInMaxSlackApportionedIncomingPath > slackApportioned)
					slackApportioned = slackApportionedInMaxSlackApportionedIncomingPath;
			}
		}
		
		if(nodes[nodeIndex].robEntry.getInstruction().getOperationType() == OperationType.load)
		{
			int dataAccessHeirarchyLatency = (int)((containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLatency()
					+ containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getNextLevelCache(0).getLatency())/containingCore.getStepSize());
			slackApportioned += dataAccessHeirarchyLatency;
		}
		
		return slackApportioned;
	}
	
	public void criticalityDump()
	{
		StringBuilder dumpfilename = new StringBuilder();
		dumpfilename.append(SimulationConfig.outputFileName);
		dumpfilename.append("_criticalityDump.txt");
		
		try {
			FileWriter f = new FileWriter(dumpfilename.toString());
			Iterator<Entry<Long, SlackCounters>> it = slackCountsForDump.entrySet().iterator();
		    while (it.hasNext()) {
		        Map.Entry<Long, SlackCounters> pair = (Map.Entry<Long, SlackCounters>)it.next();		        
		        SlackCounters counters = pair.getValue();
		        f.write(String.format("0x%016X", (int)pair.getKey().intValue()));
		        f.write("\t");
		        f.write(counters.operation);
		        f.write("\t");
		        f.write(String.valueOf(counters.numDynamicInstances));
		        f.write("\t");
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.globalSlackCounts[i]));
		        	f.write("\t");
		        }
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.localSlackCounts[i]));
		        	f.write("\t");
		        }
		        for(int i = 0; i < SlackCounters.counterSize; i++)
		        {
		        	f.write(String.valueOf(counters.apportionedSlackCounts[i]));
		        	f.write("\t");
		        }
		        f.write("\n");
		        
		        it.remove(); // avoids a ConcurrentModificationException
		    }
		    f.close();
		} catch (IOException e) {
			System.err.println("criticality dump: file write error");
		}	
	}
	
	public void graphSnapshot()
	{
		StringBuilder graphfilename = new StringBuilder();
		graphfilename.append(SimulationConfig.outputFileName);
		graphfilename.append("_graph.gv");
		
		int s = startIndex;
		if(graphModel == GraphModel.Fields)
			s = s - 1;
		
		try {
			FileWriter f = new FileWriter(graphfilename.toString());
			
			f.write("digraph criticality_graph {\n");
			
			for(int i = s; i < endIndex; i++)
			{
				for(int j = s; j < endIndex; j++)
				{
					if(edges[i][j] > -1)
					{
						f.write(String.valueOf(i));
						f.write(" -> ");
						f.write(String.valueOf(j));
						f.write(" [label=\"" + String.valueOf(edges[i][j]) + "\"");
						if(nodes[i].globalSlack == 0 && nodes[j].globalSlack == 0)
						{
							f.write(" ,style=bold, color=red");
						}
						f.write("];\n");
					}
				}
			}
			
			for(int i = s; i < endIndex; i++)
			{
				f.write(String.valueOf(i));
				f.write(" [label=\"");
				f.write(String.valueOf(nodes[i].robEntry.getInstruction().getSerialNo()));
				f.write(" ");
				f.write(String.format("0x%016X", (int)(nodes[i].robEntry.getInstruction().getCISCProgramCounter())));
				f.write(" ");
				f.write(nodes[i].robEntry.getInstruction().getOperationType().name());
				f.write(" ");
				if(graphModel == GraphModel.Fields && i%3 == 1)
					f.write(String.valueOf((int)((nodes[i].robEntry.executionCompleteTime - nodes[i].robEntry.issueTime)/coreStepSize)));
				else
					f.write(String.valueOf(nodes[i].weight));
				f.write("; ");
//				f.write(String.valueOf(nodes[i].ASAPSchedule));
//				f.write(" ");
//				f.write(String.valueOf(nodes[i].globalALAPSchedule));
//				f.write(" ");
//				f.write(String.valueOf(nodes[i].localALAPSchedule));
//				f.write(" ");
				f.write(String.valueOf(nodes[i].globalSlack));
				f.write(" ");
				f.write(String.valueOf(nodes[i].localSlack));
				f.write(" ");
				f.write(String.valueOf(nodes[i].apportionedSlack));
				f.write("\"");
				if(nodes[i].globalSlack == 0)
					f.write(" shape=box ");
				if(i%3 == 0 && graphModel == GraphModel.Fields)
					f.write(" color=yellow");
				if(i%3 == 1 && graphModel == GraphModel.Fields)
					f.write(" color=green");
				f.write("];\n");
			}
			
			f.write("}\n");
			
		    f.close();
		} catch (IOException e) {
			System.err.println("graph snapshot: file write error");
		}
	}
	
}

class Node {
	ReorderBufferEntry robEntry;
	int weight;
	
	int ASAPSchedule;
	int globalALAPSchedule;
	int localALAPSchedule;
	
	int localSlack;
	int globalSlack;
	int apportionedSlack;
	
	Node() {
		robEntry = new ReorderBufferEntry(0, null);
		robEntry.setInstruction(new Instruction());
		weight = -1;
		ASAPSchedule = -1;
		globalALAPSchedule = Integer.MAX_VALUE;
		localALAPSchedule = Integer.MAX_VALUE;
		localSlack = -1;
		globalSlack = -1;
		apportionedSlack = -1;
	}
}

class SlackCounters {
	//one object per encountered PC
	String operation;
	int numDynamicInstances;
	int localSlackCounts[];
	int globalSlackCounts[];
	int apportionedSlackCounts[];
	
	static int counterSize = 1000;
	
	public SlackCounters() {
		localSlackCounts = new int[counterSize];
		globalSlackCounts = new int[counterSize];
		apportionedSlackCounts = new int[counterSize];
	}
}
