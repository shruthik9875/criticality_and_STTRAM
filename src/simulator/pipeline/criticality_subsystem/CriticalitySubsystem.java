package pipeline.criticality_subsystem;

import generic.Core;
import generic.OperationType;
import main.ArchitecturalComponent;
import memorysystem.APM.APM;

public class CriticalitySubsystem {
	
	Core containingCore;
	public Graph graph;
	public PredictorTable[] localSlackPredictorTable;
	public PredictorTable[] globalSlackPredictorTable;
	public PredictorTable[] apportionedSlackPredictorTable;
	public static PredictorTable datalinePredictorTable;
	public static PredictorTable PCPredictorTable;
	public APM APMsubsystem;
	
	public CriticalitySubsystem(Core containingCore)
	{
		this.containingCore = containingCore;
		APMsubsystem = new APM(containingCore.getCoreConfig().DBPTCounter,containingCore.getCoreConfig().WBPTCounter,containingCore.getCoreConfig().PredictorTableSize, 
		containingCore.getCoreConfig().RPSsize, containingCore.getCoreConfig().RPSassociativity, containingCore.getCoreConfig().WPSsize, containingCore.getCoreConfig().WPSassociativity);
		this.graph = new Graph(containingCore.getCoreConfig().graphModel,
					containingCore.getCoreConfig().windowSize,
					containingCore);
			
		/*this.localSlackPredictorTable = new PredictorTable[250]; //localSlackPredictorTable[i] tells us if a particular PC has a local slack >= i
		this.globalSlackPredictorTable = new PredictorTable[250];
		this.apportionedSlackPredictorTable = new PredictorTable[250];
		
		for(int i = 0; i < 250; i++)
		{
			this.localSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold);
			
			this.globalSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold);
			
			this.apportionedSlackPredictorTable[i] = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold);
		}*/
		
		this.datalinePredictorTable = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold,
				    containingCore.getCoreConfig().Increment, 
				    containingCore.getCoreConfig().Decrement,
				    containingCore.getCoreConfig().gslack,
				    containingCore.getCoreConfig().CounterInitialValue);
		
		this.PCPredictorTable = new PredictorTable(containingCore.getCoreConfig().counterModel,
					containingCore.getCoreConfig().numEntriesPredictorTable,
					containingCore.getCoreConfig().counterWidth,
					containingCore.getCoreConfig().counterThreshold,
				    containingCore.getCoreConfig().Increment, 
				    containingCore.getCoreConfig().Decrement,
				    containingCore.getCoreConfig().gslack,
				    containingCore.getCoreConfig().CounterInitialValue);
		
//		this.localSlackPredictorTable[0] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[1] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[2] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[3] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[4] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[5] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[6] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[7] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[8] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[9] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[10] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[11] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[12] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[13] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[14] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[15] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[16] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[17] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[18] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[60] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[61] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[192] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[193] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[200] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.localSlackPredictorTable[249] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[0] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[1] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[2] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[3] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[4] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[5] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[6] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[7] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[8] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[9] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[10] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[11] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[12] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[13] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[14] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[15] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[16] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[17] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[18] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[60] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[61] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[192] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[193] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[200] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.globalSlackPredictorTable[249] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[0] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[1] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[2] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[3] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[4] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[5] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[6] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[7] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[8] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[9] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[10] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[11] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[12] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[13] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[14] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[15] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[16] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[17] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[18] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[60] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[61] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[192] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[193] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[200] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
//		
//		this.apportionedSlackPredictorTable[249] = new PredictorTable(containingCore.getCoreConfig().counterModel,
//				containingCore.getCoreConfig().numEntriesPredictorTable,
//				containingCore.getCoreConfig().counterWidth,
//				containingCore.getCoreConfig().counterThreshold);
	}
	
	public void train()
	{
		long lastValidIPSeen = -1;
		for(int i = graph.startIndex; i < graph.endIndex; i = i + graph.increment)
		{
			//long PC = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
			
			/*int localSlack = graph.nodes[i].localSlack;
			for(int j = 0; j < 250; j++)
			{
				if(localSlack >= j)
				{
					if(localSlackPredictorTable[j] != null)
					{
						localSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(localSlackPredictorTable[j] != null)
					{
						localSlackPredictorTable[j].train(PC, false);
					}
				}
			}
			
			int globalSlack = graph.nodes[i].globalSlack;
			for(int j = 0; j < 250; j++)
			{
				if(globalSlack >= j)
				{
					if(globalSlackPredictorTable[j] != null)
					{
						globalSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(globalSlackPredictorTable[j] != null)
					{
						globalSlackPredictorTable[j].train(PC, false);
					}
				}
			}
			
			int apportionedSlack = graph.nodes[i].apportionedSlack;
			for(int j = 0; j < 250; j++)
			{
				if(apportionedSlack >= j)
				{
					if(apportionedSlackPredictorTable[j] != null)
					{
						apportionedSlackPredictorTable[j].train(PC, true);
					}
				}
				else
				{
					if(apportionedSlackPredictorTable[j] != null)
					{
						apportionedSlackPredictorTable[j].train(PC, false);
					}
				}
			}*/
			
			if(graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter() != -1)
				lastValidIPSeen = graph.nodes[i].robEntry.getInstruction().getCISCProgramCounter();
			
			if(graph.nodes[i].robEntry.getInstruction().getOperationType() == OperationType.load)
			{
				if(graph.nodes[i].globalSlack < ArchitecturalComponent.getCore(0).getCoreConfig().gslack)
				{
					datalinePredictorTable.train(
							containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(graph.nodes[i].robEntry.getInstruction().getSourceOperand1MemValue()), true);
					PCPredictorTable.train(lastValidIPSeen, true);
				}
				else
				{
					datalinePredictorTable.train(
							containingCore.getExecEngine().getCoreMemorySystem().getL1Cache().getLineAddress(graph.nodes[i].robEntry.getInstruction().getSourceOperand1MemValue()), false);
					PCPredictorTable.train(lastValidIPSeen, false);
				}
			}
		}
	}
	
	//returns the predicted slack
	public int predictLocalSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(localSlackPredictorTable[i] != null)
			{
				if(localSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		return 0;
	}
	
	//returns the predicted slack
	public int predictGlobalSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(globalSlackPredictorTable[i] != null)
			{
				if(globalSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		return 0;
	}
	
	//returns the predicted slack
	public int predictApportionedSlack(long PC)
	{
		int predictedSlack = 0;
		for(int i = 0; i < 250; i++)
		{
			if(apportionedSlackPredictorTable[i] != null)
			{
				if(apportionedSlackPredictorTable[i].predict(PC) == 0)
				{
					return predictedSlack;
				}
				predictedSlack = i;
			}
		}
		return 0;
	}

}
